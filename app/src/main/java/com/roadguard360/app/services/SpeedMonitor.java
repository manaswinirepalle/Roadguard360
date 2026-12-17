package com.roadguard360.app.services;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Reads GPS speed updates from Android LocationManager. No network or map API
 * is used. The monitor exposes the latest trustworthy reading to the UI and
 * marks stale/unreliable data instead of pretending a value is live.
 */
public final class SpeedMonitor {

    public enum Status {
        IDLE,
        NO_PERMISSION,
        LOCATION_DISABLED,
        GPS_UNAVAILABLE,
        WAITING_FOR_GPS,
        GPS_WEAK,
        SAFE,
        OVER_LIMIT
    }

    public static final float DEFAULT_LIMIT_KMH = 50f;
    public static final float MIN_LIMIT_KMH = 10f;
    public static final float MAX_LIMIT_KMH = 160f;
    static final long UPDATE_INTERVAL_MS = 1000L;
    static final float MIN_DISTANCE_M = 0f;
    static final long STALE_AFTER_MS = 8000L;
    static final float MAX_ACCURACY_M = 35f;
    static final float MAX_PLAUSIBLE_SPEED_KMH = 220f;
    static final float MAX_JUMP_KMH_PER_SECOND = 45f;
    static final float SPEED_SMOOTHING_ALPHA = 0.35f;
    static final float WARNING_TOLERANCE_KMH = 2f;
    static final float WARNING_RESET_BELOW_LIMIT_KMH = 1f;

    public static final class Reading {
        public final Status status;
        @Nullable public final Float speedKmh;
        public final int limitKmh;
        public final long lastFixElapsedRealtimeMs;
        public final long lastFixWallClockMs;
        @Nullable public final Float accuracyM;
        public final boolean stale;
        public final boolean reliable;
        @Nullable public final Double latitude;
        @Nullable public final Double longitude;
        public final boolean positionUsable;

        Reading(Status status, @Nullable Float speedKmh, int limitKmh,
                long lastFixElapsedRealtimeMs, long lastFixWallClockMs,
                @Nullable Float accuracyM, boolean stale, boolean reliable,
                @Nullable Double latitude, @Nullable Double longitude,
                boolean positionUsable) {
            this.status = status;
            this.speedKmh = speedKmh;
            this.limitKmh = limitKmh;
            this.lastFixElapsedRealtimeMs = lastFixElapsedRealtimeMs;
            this.lastFixWallClockMs = lastFixWallClockMs;
            this.accuracyM = accuracyM;
            this.stale = stale;
            this.reliable = reliable;
            this.latitude = latitude;
            this.longitude = longitude;
            this.positionUsable = positionUsable;
        }

        public static Reading idle(int limitKmh) {
            return new Reading(Status.IDLE, null, limitKmh, 0L, 0L, null,
                    false, false, null, null, false);
        }

        public static Reading permissionNeeded(int limitKmh) {
            return new Reading(Status.NO_PERMISSION, null, limitKmh, 0L, 0L, null,
                    false, false, null, null, false);
        }
    }

    private final Context appContext;
    private final LocationManager locationManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<Reading> readingLiveData;
    private final Runnable staleChecker = this::refreshStaleState;

    private LocationListener locationListener;
    private boolean monitoring;
    private int limitKmh = 50;
    private float smoothedSpeedKmh = -1f;
    private long lastAcceptedElapsedMs = 0L;
    private long lastFixElapsedMs = 0L;
    private long lastFixWallClockMs = 0L;
    @Nullable private Float lastAccuracyM = null;
    @Nullable private Float lastDisplaySpeedKmh = null;
    @Nullable private Double lastLatitude = null;
    @Nullable private Double lastLongitude = null;
    private boolean lastPositionUsable = false;

    public SpeedMonitor(@NonNull Context context) {
        appContext = context.getApplicationContext();
        locationManager = (LocationManager) appContext.getSystemService(Context.LOCATION_SERVICE);
        readingLiveData = new MutableLiveData<>(Reading.idle(limitKmh));
    }

    public LiveData<Reading> reading() { return readingLiveData; }

    public boolean isMonitoring() { return monitoring; }

    public int getLimitKmh() { return limitKmh; }

    public void setLimitKmh(int limitKmh) {
        this.limitKmh = clampLimit(limitKmh);
        if (!monitoring) {
            readingLiveData.setValue(Reading.idle(this.limitKmh));
        } else {
            publishCurrentState();
        }
    }

    public static int clampLimit(int value) {
        if (value < (int) MIN_LIMIT_KMH) return (int) MIN_LIMIT_KMH;
        if (value > (int) MAX_LIMIT_KMH) return (int) MAX_LIMIT_KMH;
        return value;
    }

    public boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    public boolean isLocationEnabled() {
        if (locationManager == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { return locationManager.isLocationEnabled(); } catch (RuntimeException ignored) { }
        }
        try {
            return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                    || locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public boolean isGpsProviderAvailable() {
        if (locationManager == null) return false;
        try {
            return locationManager.getAllProviders().contains(LocationManager.GPS_PROVIDER);
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void start() {
        if (monitoring) return;
        if (!hasLocationPermission()) {
            publish(Status.NO_PERMISSION, null, false, false);
            return;
        }
        if (locationManager == null || !isGpsProviderAvailable()) {
            publish(Status.GPS_UNAVAILABLE, null, false, false);
            return;
        }
        if (!isLocationEnabled()) {
            publish(Status.LOCATION_DISABLED, null, false, false);
            return;
        }
        locationListener = new LocationListener() {
            @Override public void onLocationChanged(@NonNull Location location) { handleLocation(location); }
            @Override public void onLocationChanged(@NonNull java.util.List<Location> locations) {
                if (!locations.isEmpty()) handleLocation(locations.get(locations.size() - 1));
            }
            @Override public void onProviderDisabled(@NonNull String provider) { publishCurrentState(); }
            @Override public void onProviderEnabled(@NonNull String provider) { publishCurrentState(); }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) { /* deprecated; ignored */ }
        };
        try {
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER,
                    UPDATE_INTERVAL_MS, MIN_DISTANCE_M, locationListener, Looper.getMainLooper());
            // Also request network provider only as a fallback for fix availability? No - speed must be trustworthy.
            monitoring = true;
            publish(Status.WAITING_FOR_GPS, null, false, false);
            scheduleStaleCheck();
        } catch (SecurityException e) {
            monitoring = false;
            locationListener = null;
            publish(Status.NO_PERMISSION, null, false, false);
        } catch (RuntimeException e) {
            monitoring = false;
            locationListener = null;
            publish(Status.GPS_UNAVAILABLE, null, false, false);
        }
    }

    public void stop() {
        monitoring = false;
        mainHandler.removeCallbacks(staleChecker);
        if (locationManager != null && locationListener != null) {
            try { locationManager.removeUpdates(locationListener); } catch (RuntimeException ignored) { }
        }
        locationListener = null;
        smoothedSpeedKmh = -1f;
        lastAcceptedElapsedMs = 0L;
        lastFixElapsedMs = 0L;
        lastFixWallClockMs = 0L;
        lastAccuracyM = null;
        lastDisplaySpeedKmh = null;
        lastLatitude = null;
        lastLongitude = null;
        lastPositionUsable = false;
        readingLiveData.setValue(Reading.idle(limitKmh));
    }

    private void scheduleStaleCheck() {
        mainHandler.removeCallbacks(staleChecker);
        mainHandler.postDelayed(staleChecker, 2000L);
    }

    private void refreshStaleState() {
        if (!monitoring) return;
        if (lastFixElapsedMs > 0L) {
            long age = SystemClock.elapsedRealtime() - lastFixElapsedMs;
            if (age > STALE_AFTER_MS) {
                publish(Status.WAITING_FOR_GPS, null, true, false);
            } else {
                publishCurrentState();
            }
        } else {
            publish(Status.WAITING_FOR_GPS, null, false, false);
        }
        scheduleStaleCheck();
    }

    private void handleLocation(@NonNull Location location) {
        if (!monitoring) return;
        lastFixElapsedMs = SystemClock.elapsedRealtime();
        lastFixWallClockMs = System.currentTimeMillis();
        lastAccuracyM = location.hasAccuracy() ? location.getAccuracy() : null;

        // Coordinates are evaluated independently of speed. A GPS fix without
        // a speed value can still be usable for nearby-hazard distance checks.
        lastLatitude = null;
        lastLongitude = null;
        lastPositionUsable = lastAccuracyM != null
                && lastAccuracyM <= MAX_ACCURACY_M
                && hasValidCoordinates(location.getLatitude(), location.getLongitude());
        if (lastPositionUsable) {
            lastLatitude = location.getLatitude();
            lastLongitude = location.getLongitude();
        }

        if (!isLocationEnabled()) {
            publish(Status.LOCATION_DISABLED, null, false, false);
            return;
        }

        if (!location.hasSpeed()) {
            publish(Status.GPS_WEAK, lastDisplaySpeedKmh, false, false);
            return;
        }
        float accuracy = lastAccuracyM == null ? Float.MAX_VALUE : lastAccuracyM;
        float rawSpeedKmh = location.getSpeed() * 3.6f;
        if (rawSpeedKmh < 0f || rawSpeedKmh > MAX_PLAUSIBLE_SPEED_KMH) {
            publish(Status.GPS_WEAK, lastDisplaySpeedKmh, false, false);
            return;
        }
        if (accuracy > MAX_ACCURACY_M) {
            publish(Status.GPS_WEAK, lastDisplaySpeedKmh, false, false);
            return;
        }

        long nowElapsed = lastFixElapsedMs;
        if (lastAcceptedElapsedMs > 0L && smoothedSpeedKmh >= 0f) {
            long deltaMs = Math.max(1L, nowElapsed - lastAcceptedElapsedMs);
            float maxJump = MAX_JUMP_KMH_PER_SECOND * (deltaMs / 1000f);
            if (Math.abs(rawSpeedKmh - smoothedSpeedKmh) > Math.max(25f, maxJump)) {
                // Sudden jump: treat as unreliable sample.
                publish(Status.GPS_WEAK, lastDisplaySpeedKmh, false, false);
                return;
            }
            smoothedSpeedKmh = (SPEED_SMOOTHING_ALPHA * rawSpeedKmh) + ((1f - SPEED_SMOOTHING_ALPHA) * smoothedSpeedKmh);
        } else {
            smoothedSpeedKmh = rawSpeedKmh;
        }
        lastAcceptedElapsedMs = nowElapsed;
        lastDisplaySpeedKmh = smoothedSpeedKmh;

        Status status = smoothedSpeedKmh >= (limitKmh + WARNING_TOLERANCE_KMH) ? Status.OVER_LIMIT : Status.SAFE;
        publish(status, smoothedSpeedKmh, false, true);
    }

    private void publishCurrentState() {
        if (!monitoring) return;
        if (!hasLocationPermission()) { publish(Status.NO_PERMISSION, null, false, false); return; }
        if (locationManager == null || !isGpsProviderAvailable()) { publish(Status.GPS_UNAVAILABLE, null, false, false); return; }
        if (!isLocationEnabled()) { publish(Status.LOCATION_DISABLED, null, false, false); return; }
        if (lastFixElapsedMs <= 0L) { publish(Status.WAITING_FOR_GPS, null, false, false); return; }
        long age = SystemClock.elapsedRealtime() - lastFixElapsedMs;
        if (age > STALE_AFTER_MS) { publish(Status.WAITING_FOR_GPS, null, true, false); return; }
        if (lastDisplaySpeedKmh == null) { publish(Status.GPS_WEAK, null, false, false); return; }
        Status status = lastDisplaySpeedKmh >= (limitKmh + WARNING_TOLERANCE_KMH) ? Status.OVER_LIMIT : Status.SAFE;
        publish(status, lastDisplaySpeedKmh, false, true);
    }

    private void publish(Status status, @Nullable Float speedKmh, boolean stale, boolean reliable) {
        boolean positionUsable = !stale
                && lastPositionUsable
                && lastLatitude != null
                && lastLongitude != null
                && status != Status.NO_PERMISSION
                && status != Status.LOCATION_DISABLED
                && status != Status.GPS_UNAVAILABLE;
        readingLiveData.postValue(new Reading(status, speedKmh, limitKmh,
                lastFixElapsedMs, lastFixWallClockMs, lastAccuracyM, stale, reliable,
                lastLatitude, lastLongitude, positionUsable));
    }

    private static boolean hasValidCoordinates(double latitude, double longitude) {
        return !Double.isNaN(latitude) && !Double.isInfinite(latitude)
                && !Double.isNaN(longitude) && !Double.isInfinite(longitude)
                && latitude >= -90d && latitude <= 90d
                && longitude >= -180d && longitude <= 180d;
    }
}
