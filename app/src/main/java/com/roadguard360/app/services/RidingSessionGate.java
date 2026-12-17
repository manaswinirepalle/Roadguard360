package com.roadguard360.app.services;

import android.app.Activity;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.activities.WelcomeActivity;
import com.roadguard360.app.models.AppMode;
import com.roadguard360.app.ui.helmet.HelmetSafetyActivity;

/** Central gate for riding-only screens. Emergency and general screens never use it. */
public final class RidingSessionGate {

    private RidingSessionGate() {
    }

    /** Returns true when the caller may continue; otherwise shows a mode/verification choice. */
    public static boolean ensureUnlocked(@NonNull Activity activity) {
        RidingSessionManager manager = manager(activity);
        if (manager.isRidingUnlocked()) {
            return true;
        }

        boolean explore = !manager.hasChosenMode() || manager.mode() == AppMode.EXPLORE;
        int title = explore
                ? R.string.riding_locked_explore_title
                : R.string.riding_locked_title;
        int message = explore
                ? R.string.riding_locked_explore_message
                : R.string.riding_locked_rider_message;
        int action = explore
                ? R.string.riding_locked_switch_mode
                : R.string.riding_locked_verify;

        new MaterialAlertDialogBuilder(activity)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(action, (dialog, which) -> {
                    Intent intent = explore
                            ? new Intent(activity, WelcomeActivity.class)
                            : new Intent(activity, HelmetSafetyActivity.class);
                    if (explore) {
                        intent.putExtra(WelcomeActivity.EXTRA_FORCE_CHOICE, true);
                    }
                    activity.startActivity(intent);
                    activity.finish();
                })
                .setNegativeButton(R.string.riding_locked_cancel,
                        (dialog, which) -> activity.finish())
                .setOnCancelListener(dialog -> activity.finish())
                .show();
        return false;
    }

    public static boolean isUnlocked(@NonNull AppCompatActivity activity) {
        return manager(activity).isRidingUnlocked();
    }

    private static RidingSessionManager manager(@NonNull Activity activity) {
        return ((RoadGuardApplication) activity.getApplication()).ridingSessionManager();
    }
}
