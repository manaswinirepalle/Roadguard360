package com.roadguard360.app.services;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.models.AlertRadiusPreference;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.NearbyHazard;
import com.roadguard360.app.models.VerificationStatus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Pure local hazard-distance logic. No Android location service, network call
 * or database access lives here. Every result is derived from records already
 * stored in Room and a fresh device location supplied by the caller.
 */
public final class HazardProximity {

    /** Reports older than this are not treated as live nearby warnings. */
    public static final long MAX_REPORT_AGE_MS = 30L * 24L * 60L * 60L * 1000L;

    private static final double EARTH_RADIUS_M = 6_371_008.8d;

    private HazardProximity() { }

    public static boolean isValidCoordinate(double latitude, double longitude) {
        return !Double.isNaN(latitude) && !Double.isInfinite(latitude)
                && !Double.isNaN(longitude) && !Double.isInfinite(longitude)
                && latitude >= -90d && latitude <= 90d
                && longitude >= -180d && longitude <= 180d;
    }

    /**
     *Great-circle distance using the haversine formula. It is appropriate for
     *the short distances used by road alerts and is accurate to well below one
     *metre for typical city-scale separations.
     */
    public static double distanceMeters(
            double fromLatitude,
            double fromLongitude,
            double toLatitude,
            double toLongitude) {
        if (!isValidCoordinate(fromLatitude, fromLongitude)
                || !isValidCoordinate(toLatitude, toLongitude)) {
            return Double.POSITIVE_INFINITY;
        }

        double latitudeDelta = Math.toRadians(toLatitude - fromLatitude);
        double longitudeDelta = Math.toRadians(toLongitude - fromLongitude);
        double fromLatRad = Math.toRadians(fromLatitude);
        double toLatRad = Math.toRadians(toLatitude);

        double sinLat = Math.sin(latitudeDelta / 2d);
        double sinLon = Math.sin(longitudeDelta / 2d);
        double a = sinLat * sinLat
                + Math.cos(fromLatRad) * Math.cos(toLatRad) * sinLon * sinLon;
        // Guard against tiny rounding errors just outside [0, 1].
        a = Math.max(0d, Math.min(1d, a));
        return 2d * EARTH_RADIUS_M * Math.atan2(Math.sqrt(a), Math.sqrt(1d - a));
    }

    public static long effectiveUpdatedAt(@Nullable SavedHazard hazard) {
        if (hazard == null) return 0L;
        return hazard.lastUpdatedAt > 0L
                ? hazard.lastUpdatedAt
                : hazard.reportedAt;
    }

    public static boolean isFreshEnough(long updatedAt, long nowMs) {
        if (updatedAt <= 0L || nowMs <= 0L || updatedAt > nowMs) {
            return false;
        }
        return nowMs - updatedAt <= MAX_REPORT_AGE_MS;
    }

    /**
     * Creates a proximity result only when the saved record has usable
     * coordinates and a plausible, recent update time.
     */
    @Nullable
    public static NearbyHazard evaluate(
            @Nullable SavedHazard hazard,
            double userLatitude,
            double userLongitude,
            long nowMs) {
        if (hazard == null || !isValidCoordinate(hazard.latitude, hazard.longitude)) {
            return null;
        }
        long updatedAt = effectiveUpdatedAt(hazard);
        if (!isFreshEnough(updatedAt, nowMs)) {
            return null;
        }
        double distance = distanceMeters(
                userLatitude, userLongitude, hazard.latitude, hazard.longitude);
        if (Double.isInfinite(distance) || Double.isNaN(distance)) {
            return null;
        }
        return new NearbyHazard(
                hazard,
                HazardCategory.fromStored(hazard.hazardType),
                VerificationStatus.fromStored(hazard.verificationStatus),
                (float) distance,
                updatedAt);
    }

    /**
     * Returns only usable, fresh hazards inside the supplied radius, sorted by
     * distance. An empty list is not a substitute for a GPS fix.
     */
    @NonNull
    public static List<NearbyHazard> findNearby(
            @NonNull List<SavedHazard> hazards,
            double userLatitude,
            double userLongitude,
            int radiusM,
            long nowMs) {
        int sanitizedRadius = AlertRadiusPreference.sanitize(radiusM);
        List<NearbyHazard> nearby = new ArrayList<>();
        for (SavedHazard hazard : hazards) {
            NearbyHazard candidate = evaluate(
                    hazard, userLatitude, userLongitude, nowMs);
            if (candidate != null && candidate.distanceM <= sanitizedRadius) {
                nearby.add(candidate);
            }
        }
        Collections.sort(nearby, Comparator
                .comparingDouble((NearbyHazard item) -> item.distanceM)
                .thenComparingLong(item -> item.hazard.id));
        return nearby;
    }
}
