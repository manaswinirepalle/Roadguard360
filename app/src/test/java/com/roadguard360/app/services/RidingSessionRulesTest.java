package com.roadguard360.app.services;

import com.roadguard360.app.models.AppMode;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RidingSessionRulesTest {

    @Test
    public void ridingUnlocked_requiresRiderModeAndActiveSession() {
        assertFalse(RidingSessionRules.isRidingUnlocked(AppMode.EXPLORE, true));
        assertFalse(RidingSessionRules.isRidingUnlocked(AppMode.RIDER, false));
        assertTrue(RidingSessionRules.isRidingUnlocked(AppMode.RIDER, true));
    }

    @Test
    public void welcome_isShownOnlyBeforeModeChoice() {
        assertTrue(RidingSessionRules.shouldShowFirstWelcome(false));
        assertFalse(RidingSessionRules.shouldShowFirstWelcome(true));
    }

    @Test
    public void requiredAction_matchesSessionState() {
        assertEquals(RidingSessionRules.RequiredAction.SWITCH_MODE,
                RidingSessionRules.requiredAction(AppMode.EXPLORE, false));
        assertEquals(RidingSessionRules.RequiredAction.VERIFY_HELMET,
                RidingSessionRules.requiredAction(AppMode.RIDER, false));
        assertEquals(RidingSessionRules.RequiredAction.END_SESSION,
                RidingSessionRules.requiredAction(AppMode.RIDER, true));
    }
}
