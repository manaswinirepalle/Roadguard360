package com.roadguard360.app.utils;

public enum GreetingPeriod {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT;

    public static GreetingPeriod forHour(int hourOfDay) {
        if (hourOfDay < 0 || hourOfDay > 23) {
            throw new IllegalArgumentException("Hour must be between 0 and 23");
        }
        if (hourOfDay >= 5 && hourOfDay < 12) {
            return MORNING;
        }
        if (hourOfDay >= 12 && hourOfDay < 17) {
            return AFTERNOON;
        }
        if (hourOfDay >= 17 && hourOfDay < 21) {
            return EVENING;
        }
        return NIGHT;
    }
}
