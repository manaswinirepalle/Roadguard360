package com.roadguard360.app.services;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;

/**
 * Shared foreground-location permission flow. It is used by Speed Alert and
 * Road Alerts so both screens behave the same way without maintaining separate
 * permission handlers. No background location is requested or used.
 */
public final class LocationPermissionController {

    private static final String[] LOCATION_PERMISSIONS = {
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
    };

    private final AppCompatActivity activity;
    private final Runnable onGranted;
    private final Runnable onDenied;
    private final ActivityResultLauncher<String[]> launcher;
    @StringRes private final int rationaleRes;
    @StringRes private final int permanentlyDeniedRes;
    @StringRes private final int neededToastRes;

    public LocationPermissionController(
            @NonNull AppCompatActivity activity,
            @NonNull Runnable onGranted,
            @NonNull Runnable onDenied,
            @StringRes int rationaleRes,
            @StringRes int permanentlyDeniedRes,
            @StringRes int neededToastRes) {
        this.activity = activity;
        this.onGranted = onGranted;
        this.onDenied = onDenied;
        this.rationaleRes = rationaleRes;
        this.permanentlyDeniedRes = permanentlyDeniedRes;
        this.neededToastRes = neededToastRes;
        launcher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                result -> {
                    boolean fine = Boolean.TRUE.equals(
                            result.get(Manifest.permission.ACCESS_FINE_LOCATION));
                    boolean coarse = Boolean.TRUE.equals(
                            result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (fine || coarse) {
                        onGranted.run();
                    } else {
                        showDeniedState();
                    }
                });
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(
                activity, Manifest.permission.ACCESS_FINE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(
                activity, Manifest.permission.ACCESS_COARSE_LOCATION)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    public boolean canAskAgain() {
        return ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.ACCESS_FINE_LOCATION)
                || ActivityCompat.shouldShowRequestPermissionRationale(
                activity, Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    /** Must be called in response to an explicit user action. */
    public void request() {
        if (hasPermission()) {
            onGranted.run();
            return;
        }
        if (canAskAgain()) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(rationaleRes)
                    .setPositiveButton(R.string.location_permission_allow,
                            (dialog, which) -> launcher.launch(LOCATION_PERMISSIONS))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        launcher.launch(LOCATION_PERMISSIONS);
    }

    public void showDeniedState() {
        onDenied.run();
        if (!hasPermission() && !canAskAgain()) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(permanentlyDeniedRes)
                    .setPositiveButton(R.string.open_settings,
                            (dialog, which) -> openAppSettings(activity))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        Toast.makeText(activity, neededToastRes, Toast.LENGTH_SHORT).show();
    }

    public static void openAppSettings(@NonNull Context context) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", context.getPackageName(), null));
        context.startActivity(intent);
    }
}
