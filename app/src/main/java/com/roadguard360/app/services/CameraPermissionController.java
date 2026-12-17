package com.roadguard360.app.services;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;

/**
 * Shared foreground camera-permission flow used by camera-based features.
 * No background camera access is requested or used.
 */
public final class CameraPermissionController {

    private final AppCompatActivity activity;
    private final Runnable onGranted;
    private final Runnable onDenied;
    private final ActivityResultLauncher<String> launcher;
    @StringRes private final int rationaleRes;
    @StringRes private final int permanentlyDeniedRes;
    @StringRes private final int neededToastRes;

    public CameraPermissionController(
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
                new ActivityResultContracts.RequestPermission(), granted -> {
                    if (Boolean.TRUE.equals(granted)) {
                        onGranted.run();
                    } else {
                        showDeniedState();
                    }
                });
    }

    public boolean hasPermission() {
        return ContextCompat.checkSelfPermission(activity, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    public boolean canAskAgain() {
        return activity.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA);
    }

    /** Call only from an explicit user action. */
    public void request() {
        if (hasPermission()) {
            onGranted.run();
            return;
        }
        if (canAskAgain()) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.camera_permission_title)
                    .setMessage(rationaleRes)
                    .setPositiveButton(R.string.location_permission_allow,
                            (dialog, which) -> launcher.launch(Manifest.permission.CAMERA))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        launcher.launch(Manifest.permission.CAMERA);
    }

    public void showDeniedState() {
        onDenied.run();
        if (!hasPermission() && !canAskAgain()) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(R.string.camera_permission_title)
                    .setMessage(permanentlyDeniedRes)
                    .setPositiveButton(R.string.open_settings,
                            (dialog, which) -> LocationPermissionController.openAppSettings(activity))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return;
        }
        Toast.makeText(activity, neededToastRes, Toast.LENGTH_SHORT).show();
    }

    public static boolean hasCameraFeature(@NonNull Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY);
    }
}