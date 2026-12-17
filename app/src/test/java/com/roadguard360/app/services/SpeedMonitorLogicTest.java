package com.roadguard360.app.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class SpeedMonitorLogicTest {

    @Test
    public void clampLimit_boundsValues() {
        assertEquals(10, SpeedMonitor.clampLimit(1));
        assertEquals(160, SpeedMonitor.clampLimit(999));
        assertEquals(50, SpeedMonitor.clampLimit(50));
    }

    @Test
    public void readingIdle_hasNoSpeed() {
        SpeedMonitor.Reading reading = SpeedMonitor.Reading.idle(50);
        assertEquals(SpeedMonitor.Status.IDLE, reading.status);
        assertNull(reading.speedKmh);
        assertFalse(reading.reliable);
        assertFalse(reading.stale);
        assertEquals(50, reading.limitKmh);
    }
}