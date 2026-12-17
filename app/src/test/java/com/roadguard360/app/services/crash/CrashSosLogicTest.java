package com.roadguard360.app.services.crash;

import static org.junit.Assert.*;

import org.junit.Test;

public class CrashSosLogicTest {

    @Test
    public void isLocationFresh_rejectsInvalidAndOld() {
        long now = 1_700_000_000_000L;
        assertFalse(CrashSosLogic.isLocationFresh(0L, now, 30_000L));
        assertFalse(CrashSosLogic.isLocationFresh(now - 10 * 60_000L, now, 30_000L));
    }

    @Test
    public void isLocationFresh_acceptsRecent() {
        long now = 1_700_000_000_000L;
        assertTrue(CrashSosLogic.isLocationFresh(now - 5_000L, now, 30_000L));
    }
}
