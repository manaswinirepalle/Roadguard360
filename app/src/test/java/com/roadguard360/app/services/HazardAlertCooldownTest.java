package com.roadguard360.app.services;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class HazardAlertCooldownTest {

    @Test
    public void warnsOnFirstEntryOnly() {
        HazardAlertCooldown cooldown = new HazardAlertCooldown();
        assertTrue(cooldown.check(1L, 100f, 150, 1_000L));
        assertFalse(cooldown.check(1L, 95f, 150, 2_000L));
    }

    @Test
    public void warnsAgainAfterLeavingAndReturning() {
        HazardAlertCooldown cooldown = new HazardAlertCooldown();
        assertTrue(cooldown.check(1L, 100f, 150, 1_000L));
        assertFalse(cooldown.check(1L, 220f, 150, 2_000L)); // outside radius + margin
        assertTrue(cooldown.check(1L, 120f, 150, 3_000L));
    }

    @Test
    public void cooldownNeedsTimeAndCloserApproach() {
        HazardAlertCooldown cooldown = new HazardAlertCooldown();
        assertTrue(cooldown.check(2L, 120f, 150, 1_000L));
        assertFalse(cooldown.check(2L, 110f, 150, 10_000L)); // too soon
        assertFalse(cooldown.check(2L, 118f, 150, 40_000L)); // cooled down but not meaningfully closer
        assertTrue(cooldown.check(2L, 90f, 150, 40_100L));
    }
}
