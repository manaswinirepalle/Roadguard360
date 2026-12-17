package com.roadguard360.app.services.relay;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Requests Bluetooth/nearby permissions only when user enables relay/SOS relay. */
public final class RelayPermissionController {

    public interface Callback {
        void onResult(boolean granted, boolean permanentlyDenied);
    }

    private final ComponentActivity activity;
    private final ActivityResultLauncher<String[]> launcher;
    private Callback callback;

    public RelayPermissionController(ComponentActivity activity) {
        this.activity = activity;
        this.launcher = activity.registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), this::handleResult);
    }

    public boolean hasPermissions() {
        for (String p : requiredPermissions()) {
            if (ContextCompat.checkSelfPermission(activity, p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    public void request(Callback cb) {
        this.callback = cb;
        List<String> missing = new ArrayList<>();
        for (String p : requiredPermissions()) {
            if (ContextCompat.checkSelfPermission(activity, p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        }
        if (missing.isEmpty()) { cb.onResult(true, false); return; }
        launcher.launch(missing.toArray(new String[0]));
    }

    private void handleResult(Map<String, Boolean> result) {
        boolean granted = true;
        boolean permanentlyDenied = false;
        for (String p : requiredPermissions()) {
            boolean ok = Boolean.TRUE.equals(result.get(p)) || ContextCompat.checkSelfPermission(activity, p) == PackageManager.PERMISSION_GRANTED;
            if (!ok) {
                granted = false;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !activity.shouldShowRequestPermissionRationale(p)) {
                    // could be never asked or permanently denied; treat as maybe permanently denied only when denied
                    permanentlyDenied = true;
                }
            }
        }
        if (callback != null) callback.onResult(granted, granted ? false : permanentlyDenied);
    }

    public static String[] requiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[] { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT };
        }
        // Android 11 and below: BLE scan requires location permission.
        return new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
    }

    public static boolean isSupported(Context context) {
        return context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE);
    }
}
