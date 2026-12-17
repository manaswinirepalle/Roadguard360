package com.roadguard360.app.services.crash;

import android.location.Location;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Builds the SOS message text. The app never sends SMS automatically; this is only
 * used to prefill the user's messaging app.
 */
public final class EmergencyMessageBuilder {
    private EmergencyMessageBuilder() {}

    public static String buildSosMessage(@Nullable String name, @Nullable Location location, boolean lastKnown) {
        if (location == null) return buildSosMessage(name, null, 0L, lastKnown);
        return buildSosMessage(name, new double[]{location.getLatitude(), location.getLongitude()}, location.getTime(), lastKnown);
    }

    public static String buildSosMessage(@Nullable String name, @Nullable double[] latLon, long locationTimeMs, boolean lastKnown) {
        StringBuilder sb = new StringBuilder();
        sb.append("ROADGUARD 360 SOS: Possible crash detected.");
        if (name != null && !name.trim().isEmpty()) sb.append(" Name: ").append(name.trim()).append(".");
        if (latLon != null && latLon.length == 2) {
            sb.append(lastKnown ? " Last known location: " : " Current location: ");
            sb.append(String.format(Locale.US, "https://maps.google.com/?q=%.5f,%.5f", latLon[0], latLon[1]));
            if (locationTimeMs > 0) {
                sb.append(" (location time ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date(locationTimeMs))).append(")");
            }
            sb.append(lastKnown ? ". Location may be outdated." : ".");
        } else {
            sb.append(" Location unavailable.");
        }
        sb.append(" Please check on me. Call emergency services if needed.");
        return sb.toString();
    }
}
