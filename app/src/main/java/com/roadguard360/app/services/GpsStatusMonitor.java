package com.roadguard360.app.services;

import android.content.Context;
import android.location.LocationManager;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Reports whether the device has a usable GPS provider switched on.
 * It never requests a location fix and never exposes coordinates.
 */
public final class GpsStatusMonitor {

    public enum Availability {
        UNKNOWN,
        ENABLED,
        DISABLED,
        UNSUPPORTED
    }

    private final LocationManager locationManager;
    private final MutableLiveData<Availability> availability =
            new MutableLiveData<>(Availability.UNKNOWN);

    public GpsStatusMonitor(Context context) {
        locationManager = (LocationManager) context.getApplicationContext()
                .getSystemService(Context.LOCATION_SERVICE);
    }

    public LiveData<Availability> availability() {
        return availability;
    }

    /**
     * Queries provider state. Should be called when the screen resumes so a
     * settings change made outside the app is reflected immediately.
     */
    public Availability refresh() {
        Availability current;
        try {
            if (locationManager == null) {
                current = Availability.UNSUPPORTED;
            } else if (!locationManager.getAllProviders()
                    .contains(LocationManager.GPS_PROVIDER)) {
                current = Availability.UNSUPPORTED;
            } else if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                current = Availability.ENABLED;
            } else {
                current = Availability.DISABLED;
            }
        } catch (RuntimeException exception) {
            current = Availability.UNSUPPORTED;
        }
        availability.setValue(current);
        return current;
    }
}
