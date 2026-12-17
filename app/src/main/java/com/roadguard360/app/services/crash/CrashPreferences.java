package com.roadguard360.app.services.crash;

import android.content.Context;
import android.content.SharedPreferences;

public final class CrashPreferences {
    private static final String PREFS = "crash_prefs";
    private static final String KEY_ENABLED = "auto_crash_detection_enabled";
    private static final String KEY_COUNTDOWN = "countdown_seconds";
    private static final String KEY_SENSITIVITY = "sensitivity_g";

    private final SharedPreferences prefs;
    public CrashPreferences(Context context) { prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public boolean isEnabled() { return prefs.getBoolean(KEY_ENABLED, false); } // opt-in by default
    public void setEnabled(boolean enabled) { prefs.edit().putBoolean(KEY_ENABLED, enabled).apply(); }

    public int getCountdownSeconds() {
        int v = prefs.getInt(KEY_COUNTDOWN, CrashSignalEvaluator.DEFAULT_COUNTDOWN_SECONDS);
        if (v < 5) return 5; if (v > 60) return 60; return v;
    }
    public void setCountdownSeconds(int seconds) {
        int v = Math.max(5, Math.min(60, seconds));
        prefs.edit().putInt(KEY_COUNTDOWN, v).apply();
    }

    public float getImpactG() {
        float v = prefs.getFloat(KEY_SENSITIVITY, CrashSignalEvaluator.DEFAULT_IMPACT_G);
        if (v < 3.0f) return 3.0f; if (v > 8.0f) return 8.0f; return v;
    }
    public void setImpactG(float g) {
        float v = Math.max(3.0f, Math.min(8.0f, g));
        prefs.edit().putFloat(KEY_SENSITIVITY, v).apply();
    }
}
