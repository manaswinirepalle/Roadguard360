package com.roadguard360.app.models;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.roadguard360.app.R;

/** Home-screen safety entry points and their riding-session requirement. */
public enum SafetyFeature {

    SAFE_ROUTE(
            R.string.feature_safe_route,
            R.string.feature_safe_route_hint,
            R.drawable.ic_route,
            R.color.safety_green_dark,
            R.color.safety_green_soft,
            false),
    SPEED_ALERT(
            R.string.feature_speed_alert,
            R.string.feature_speed_alert_hint,
            R.drawable.ic_speedometer,
            R.color.warning_amber_dark,
            R.color.warning_amber_soft,
            true),
    ROAD_ALERTS(
            R.string.feature_road_alerts,
            R.string.feature_road_alerts_hint,
            R.drawable.ic_warning,
            R.color.emergency_red_dark,
            R.color.emergency_red_soft,
            true),
    PEOPLE_ALERT(
            R.string.feature_people_alert,
            R.string.feature_people_alert_hint,
            R.drawable.ic_people,
            R.color.icon_navy,
            R.color.icon_navy_soft,
            true),
    HELMET_SAFETY(
            R.string.feature_helmet_safety,
            R.string.feature_helmet_safety_hint,
            R.drawable.ic_helmet,
            R.color.safety_green_dark,
            R.color.safety_green_soft,
            true),
    EMERGENCY_RELAY(
            R.string.feature_emergency_relay,
            R.string.feature_emergency_relay_hint,
            R.drawable.ic_warning,
            R.color.emergency_red_dark,
            R.color.emergency_red_soft,
            false),
    VOICE_HELP(
            R.string.feature_voice_help,
            R.string.feature_voice_help_hint,
            R.drawable.ic_mic,
            R.color.safety_green_dark,
            R.color.safety_green_soft,
            false),
    MY_SAFETY(
            R.string.feature_my_safety,
            R.string.feature_my_safety_hint,
            R.drawable.ic_shield_check,
            R.color.icon_navy,
            R.color.icon_navy_soft,
            false);

    @StringRes
    private final int labelRes;
    @StringRes
    private final int hintRes;
    @DrawableRes
    private final int iconRes;
    @ColorRes
    private final int accentColorRes;
    @ColorRes
    private final int badgeColorRes;
    private final boolean requiresRidingSession;

    SafetyFeature(
            @StringRes int labelRes,
            @StringRes int hintRes,
            @DrawableRes int iconRes,
            @ColorRes int accentColorRes,
            @ColorRes int badgeColorRes,
            boolean requiresRidingSession) {
        this.labelRes = labelRes;
        this.hintRes = hintRes;
        this.iconRes = iconRes;
        this.accentColorRes = accentColorRes;
        this.badgeColorRes = badgeColorRes;
        this.requiresRidingSession = requiresRidingSession;
    }

    @StringRes
    public int labelRes() {
        return labelRes;
    }

    @StringRes
    public int hintRes() {
        return hintRes;
    }

    @DrawableRes
    public int iconRes() {
        return iconRes;
    }

    @ColorRes
    public int accentColorRes() {
        return accentColorRes;
    }

    @ColorRes
    public int badgeColorRes() {
        return badgeColorRes;
    }

    public boolean requiresRidingSession() {
        return requiresRidingSession;
    }
}
