package com.roadguard360.app.services.crash;

import static org.junit.Assert.*;

import org.junit.Test;

public class EmergencyMessageBuilderTest {

    @Test
    public void buildSosMessage_withoutLocation_isHonest() {
        String msg = EmergencyMessageBuilder.buildSosMessage("Alex", null, 0L, false);
        assertTrue(msg.contains("ROADGUARD 360 SOS"));
        assertTrue(msg.contains("Name: Alex"));
        assertTrue(msg.contains("Location unavailable"));
    }

    @Test
    public void buildSosMessage_marksLastKnownLocation() {
        String msg = EmergencyMessageBuilder.buildSosMessage(null, new double[]{12.34, 56.78}, 1710000000000L, true);
        assertTrue(msg.contains("Last known location"));
        assertTrue(msg.contains("12.34000"));
        assertTrue(msg.contains("56.78000"));
        assertTrue(msg.contains("may be outdated"));
    }
}
