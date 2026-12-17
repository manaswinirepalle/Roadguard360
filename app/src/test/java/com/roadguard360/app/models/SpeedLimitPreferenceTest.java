package com.roadguard360.app.models;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class SpeedLimitPreferenceTest {

    @Test
    public void sanitize_clampsLowValue() {
        assertEquals(SpeedLimitPreference.MIN_LIMIT_KMH, SpeedLimitPreference.sanitize(1));
    }

    @Test
    public void sanitize_clampsHighValue() {
        assertEquals(SpeedLimitPreference.MAX_LIMIT_KMH, SpeedLimitPreference.sanitize(999));
    }

    @Test
    public void sanitize_keepsValidValue() {
        assertEquals(60, SpeedLimitPreference.sanitize(60));
    }
}