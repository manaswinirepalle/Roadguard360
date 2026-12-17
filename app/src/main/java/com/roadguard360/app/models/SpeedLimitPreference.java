package com.roadguard360.app.models;

public final class SpeedLimitPreference {
    public static final String PREFS_NAME = "roadguard_preferences";
    public static final String KEY_SPEED_LIMIT_KMH = "speed_limit_kmh";
    public static final int DEFAULT_LIMIT_KMH = 50;
    public static final int MIN_LIMIT_KMH = 10;
    public static final int MAX_LIMIT_KMH = 160;

    private SpeedLimitPreference() { }

    public static int sanitize(int value) {
        if (value < MIN_LIMIT_KMH) return MIN_LIMIT_KMH;
        if (value > MAX_LIMIT_KMH) return MAX_LIMIT_KMH;
        return value;
    }
}
