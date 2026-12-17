package com.roadguard360.app.ui.relay;

import android.Manifest;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.databinding.ActivityEmergencyRelayBinding;
import com.roadguard360.app.services.relay.EmergencyRelayManager;
import com.roadguard360.app.services.relay.EmergencyRelayMessage;
import com.roadguard360.app.services.relay.EmergencyRelayPreferences;
import com.roadguard360.app.services.relay.RelayPermissionController;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Module 08: user-controlled nearby SOS relay (BLE, best-effort). */
public final class EmergencyRelayActivity extends AppCompatActivity {

    private ActivityEmergencyRelayBinding binding;
    private RelayPermissionController permissionController;
    private EmergencyRelayPreferences prefs;
    private EmergencyRelayManager manager;
    private EmergencyRelayRepositoryAdapter repoAdapter;
    private String lastAction = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        binding = ActivityEmergencyRelayBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        RoadGuardApplication app = (RoadGuardApplication) getApplication();
        prefs = new EmergencyRelayPreferences(this);
        permissionController = new RelayPermissionController(this);
        manager = app.emergencyRelayManager();
        repoAdapter = new EmergencyRelayRepositoryAdapter(app.emergencyRelayRepository());

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.switchRelayParticipation.setChecked(prefs.isRelayEnabled());
        binding.switchShareLocation.setChecked(prefs.isShareLocationEnabled());
        binding.switchShareLocation.setEnabled(prefs.isRelayEnabled());

        binding.switchRelayParticipation.setOnCheckedChangeListener((button, checked) -> {
            if (checked) {
                requestPermissionThenEnable();
            } else {
                prefs.setRelayEnabled(false);
                manager.setParticipationEnabled(false);
                binding.switchShareLocation.setEnabled(false);
                updateStatus(manager.status().getValue());
            }
        });

        binding.switchShareLocation.setOnCheckedChangeListener((b, checked) -> prefs.setShareLocationEnabled(checked));

        binding.buttonCreateSos.setOnClickListener(v -> confirmAndCreateSos());
        binding.buttonStopRelay.setOnClickListener(v -> {
            manager.stop("Relay stopped by user.");
            prefs.setRelayEnabled(false);
            binding.switchRelayParticipation.setChecked(false);
            binding.switchShareLocation.setEnabled(false);
        });

        manager.status().observe(this, this::updateStatus);
        repoAdapter.observeAll().observe(this, events -> {
            if (events == null || events.isEmpty()) {
                binding.textEventLog.setText(R.string.relay_no_events);
            } else {
                StringBuilder sb = new StringBuilder();
                SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
                int count = 0;
                for (com.roadguard360.app.database.entity.EmergencyRelayEvent e : events) {
                    if (count++ >= 10) break;
                    sb.append(e.originatedLocally
                            ? getString(R.string.relay_event_created_locally)
                            : getString(R.string.relay_event_received))
                            .append(" | ").append(e.status)
                            .append(" | hop ").append(e.hopCount)
                            .append(" | ").append(fmt.format(new Date(e.createdAtMs)))
                            .append("\n").append(e.eventId).append("\n\n");
                }
                binding.textEventLog.setText(sb.toString().trim());
            }
        });

        // Restore manager participation state based on persisted opt-in.
        if (prefs.isRelayEnabled() && permissionController.hasPermissions()) {
            manager.setParticipationEnabled(true);
        } else if (prefs.isRelayEnabled()) {
            // user opted in before but permission now missing; don't start silently
            binding.switchRelayParticipation.setChecked(false);
            prefs.setRelayEnabled(false);
        }
        updateStatus(manager.status().getValue());
    }

    private void requestPermissionThenEnable() {
        if (!RelayPermissionController.isSupported(this)) {
            Toast.makeText(this, R.string.relay_ble_unsupported, Toast.LENGTH_LONG).show();
            binding.switchRelayParticipation.setChecked(false);
            return;
        }
        permissionController.request((granted, permanentlyDenied) -> {
            if (granted) {
                prefs.setRelayEnabled(true);
                binding.switchShareLocation.setEnabled(true);
                manager.setParticipationEnabled(true);
            } else {
                binding.switchRelayParticipation.setChecked(false);
                prefs.setRelayEnabled(false);
                binding.switchShareLocation.setEnabled(false);
                Toast.makeText(this, permanentlyDenied ? R.string.relay_permission_denied_settings : R.string.relay_permission_required, Toast.LENGTH_LONG).show();
                updateStatus(manager.status().getValue());
            }
        });
    }

    private void confirmAndCreateSos() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.relay_create_confirm_title)
                .setMessage(R.string.relay_create_confirm_body)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.relay_create_sos, (d, w) -> createSos())
                .show();
    }

    private void createSos() {
        if (!prefs.isRelayEnabled() || !permissionController.hasPermissions()) {
            // allow creating local SOS record but warn clearly; ask to enable relay
            Toast.makeText(this, R.string.relay_enable_before_send, Toast.LENGTH_LONG).show();
        }
        String senderId = prefs.getOrCreateDeviceId();
        Double lat = null;
        Double lon = null;
        long locTs = 0L;
        if (prefs.isShareLocationEnabled()) {
            // reuse last known location only; no active tracking here
            android.location.Location loc = getLastKnownLocationSafe();
            if (loc != null) {
                lat = loc.getLatitude();
                lon = loc.getLongitude();
                locTs = loc.getTime();
            }
        }
        EmergencyRelayMessage msg = EmergencyRelayMessage.createNew(
                senderId,
                "HIGH",
                lat,
                lon,
                locTs,
                null,
                System.currentTimeMillis());
        manager.broadcastSos(msg);
        Toast.makeText(this, R.string.relay_sos_created, Toast.LENGTH_LONG).show();
    }

    @Nullable
    private android.location.Location getLastKnownLocationSafe() {
        try {
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED
                    && androidx.core.content.ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return null;
            }
            android.location.LocationManager lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
            if (lm == null) return null;
            android.location.Location best = null;
            for (String p : lm.getProviders(true)) {
                android.location.Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
            return best;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void updateStatus(@Nullable EmergencyRelayManager.RelayStatus status) {
        if (status == null) return;
        lastAction = status.lastAction;
        binding.textRelayStatus.setText(getString(R.string.relay_status_format,
                status.participationEnabled ? getString(R.string.relay_state_on) : getString(R.string.relay_state_off),
                String.valueOf(status.nearbyDeviceCount),
                lastAction));
        String bt;
        switch (status.bluetoothState) {
            case READY: bt = getString(R.string.relay_bt_ready); break;
            case OFF: bt = getString(R.string.relay_bt_off); break;
            case UNSUPPORTED: bt = getString(R.string.relay_bt_unsupported); break;
            case NO_PERMISSION: bt = getString(R.string.relay_bt_permission); break;
            default: bt = getString(R.string.relay_bt_off);
        }
        binding.textBluetoothStatus.setText(bt);
        binding.buttonStopRelay.setEnabled(status.participationEnabled || prefs.isRelayEnabled());
    }

    /** Small adapter so Activity doesn't depend on ViewModel internals. */
    private static final class EmergencyRelayRepositoryAdapter {
        private final com.roadguard360.app.data.EmergencyRelayRepository repo;
        EmergencyRelayRepositoryAdapter(com.roadguard360.app.data.EmergencyRelayRepository repo) { this.repo = repo; }
        androidx.lifecycle.LiveData<java.util.List<com.roadguard360.app.database.entity.EmergencyRelayEvent>> observeAll() { return repo.observeAll(); }
    }
}

