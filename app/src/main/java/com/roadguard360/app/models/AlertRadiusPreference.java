package com.roadguard360.app.models;

/**
 * Locally persisted warning radius for Road Alerts. The value is a personal
 * convenience setting, not a guaranteed detection distance.
 */
public final class AlertRadiusPreference {

    public static final String PREFS_NAME = "roadguard_preferences";
    public static final String KEY_ALERT_RADIUS_M = "road_alert_radius_m";
    public static final int DEFAULT_RADIUS_M = 150;
    public static final int MIN_RADIUS_M = 50;
    public static final int MAX_RADIUS_M = 1000;

    private AlertRadiusPreference() { }

    public static int sanitize(int value) {
        if (value < MIN_RADIUS_M) return MIN_RADIUS_M;
        if (value > MAX_RADIUS_M) return MAX_RADIUS_M;
        return value;
    }
}
