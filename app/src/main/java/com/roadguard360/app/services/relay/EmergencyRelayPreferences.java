package com.roadguard360.app.services.relay;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.UUID;

/** Stores Module 08 opt-in and anonymous per-install sender ID. No personal data. */
public final class EmergencyRelayPreferences {
    private static final String PREFS = "emergency_relay_prefs";
    private static final String KEY_ENABLED = "relay_enabled";
    private static final String KEY_DEVICE_ID = "anonymous_device_id";
    private static final String KEY_SHARE_LOCATION = "share_location";

    private final SharedPreferences prefs;

    public EmergencyRelayPreferences(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isRelayEnabled() { return prefs.getBoolean(KEY_ENABLED, false); }
    public void setRelayEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_ENABLED, enabled).apply(); }

    public boolean isShareLocationEnabled() { return prefs.getBoolean(KEY_SHARE_LOCATION, false); }
    public void setShareLocationEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_SHARE_LOCATION, enabled).apply(); }

    public String getOrCreateDeviceId() {
        String id = prefs.getString(KEY_DEVICE_ID, null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString(KEY_DEVICE_ID, id).apply();
        }
        return id;
    }
}
