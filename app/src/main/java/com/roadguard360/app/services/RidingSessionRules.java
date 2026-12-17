package com.roadguard360.app.services;

import androidx.annotation.NonNull;

import com.roadguard360.app.models.AppMode;

/** Pure session rules shared by UI and unit tests. No Android state is held here. */
public final class RidingSessionRules {

    public enum RequiredAction {
        NONE,
        VERIFY_HELMET,
        SWITCH_MODE,
        END_SESSION
    }

    private RidingSessionRules() {
    }

    public static boolean isRidingUnlocked(@NonNull AppMode mode, boolean sessionActive) {
        return mode == AppMode.RIDER && sessionActive;
    }

    public static boolean shouldShowFirstWelcome(boolean modeChosen) {
        return !modeChosen;
    }

    @NonNull
    public static RequiredAction requiredAction(@NonNull AppMode mode, boolean sessionActive) {
        if (isRidingUnlocked(mode, sessionActive)) {
            return RequiredAction.END_SESSION;
        }
        return mode == AppMode.RIDER
                ? RequiredAction.VERIFY_HELMET
                : RequiredAction.SWITCH_MODE;
    }
}
