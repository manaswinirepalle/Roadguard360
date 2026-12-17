package com.roadguard360.app.ui.speed;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.roadguard360.app.R;
import com.roadguard360.app.databinding.ActivitySpeedAlertBinding;
import com.roadguard360.app.models.SpeedLimitPreference;
import com.roadguard360.app.services.RidingSessionGate;
import com.roadguard360.app.services.SpeedMonitor;

import java.text.DateFormat;
import java.util.Date;
import java.util.Locale;

public final class SpeedAlertActivity extends AppCompatActivity {

    private static final long WARNING_COOLDOWN_MS = 12_000L;

    private ActivitySpeedAlertBinding binding;
    private SpeedMonitor speedMonitor;
    private SharedPreferences preferences;
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean voiceEnabled = true;
    private boolean hasWarnedForCurrentBreach;
    private boolean awaitingRidingGate;
    private long lastWarningAtMs;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean fine = result.get(Manifest.permission.ACCESS_FINE_LOCATION);
                Boolean coarse = result.get(Manifest.permission.ACCESS_COARSE_LOCATION);
                boolean granted = Boolean.TRUE.equals(fine) || Boolean.TRUE.equals(coarse);
                if (granted) {
                    startMonitoring();
                } else {
                    showPermissionDeniedState();
                }
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RidingSessionGate.ensureUnlocked(this)) {
            awaitingRidingGate = true;
            return;
        }
        binding = ActivitySpeedAlertBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.speedToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.speedToolbar.setNavigationOnClickListener(v -> finish());

        preferences = getSharedPreferences(SpeedLimitPreference.PREFS_NAME, MODE_PRIVATE);
        int limit = SpeedLimitPreference.sanitize(
                preferences.getInt(SpeedLimitPreference.KEY_SPEED_LIMIT_KMH, SpeedLimitPreference.DEFAULT_LIMIT_KMH));

        speedMonitor = new SpeedMonitor(this);
        speedMonitor.setLimitKmh(limit);
        binding.speedLimitValue.setText(getString(R.string.speed_limit_value, limit));
        binding.voiceWarningSwitch.setChecked(true);

        binding.speedLimitChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            Integer selected = limitForChip(id);
            if (selected != null) {
                applyLimit(selected);
            } else if (id == R.id.limit_custom_chip) {
                showCustomLimitDialog();
            }
        });
        syncLimitChips(limit);

        binding.monitoringButton.setOnClickListener(v -> {
            if (speedMonitor.isMonitoring()) {
                stopMonitoring();
            } else {
                requestPermissionAndStart();
            }
        });
        binding.voiceWarningSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> voiceEnabled = isChecked);

        speedMonitor.reading().observe(this, this::renderReading);
        initTextToSpeech();
        renderReading(SpeedMonitor.Reading.idle(limit));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!awaitingRidingGate && !RidingSessionGate.isUnlocked(this)) {
            finish();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (speedMonitor != null && speedMonitor.isMonitoring()) {
            stopMonitoring();
            binding.statusMessage.setText(R.string.speed_status_stopped_left_screen);
        }
    }

    @Override
    protected void onDestroy() {
        if (speedMonitor != null) speedMonitor.stop();
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
        }
        super.onDestroy();
    }

    private void initTextToSpeech() {
        textToSpeech = new TextToSpeech(getApplicationContext(), status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) {
                int result = textToSpeech.setLanguage(Locale.getDefault());
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    int en = textToSpeech.setLanguage(Locale.US);
                    ttsReady = !(en == TextToSpeech.LANG_MISSING_DATA || en == TextToSpeech.LANG_NOT_SUPPORTED);
                }
            }
        });
    }

    private void requestPermissionAndStart() {
        if (speedMonitor.hasLocationPermission()) {
            startMonitoring();
            return;
        }
        boolean showFineRationale = ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION);
        boolean showCoarseRationale = ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (showFineRationale || showCoarseRationale) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(R.string.location_permission_rationale)
                    .setPositiveButton(R.string.location_permission_allow, (d, w) ->
                            permissionLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}))
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            permissionLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    private void startMonitoring() {
        hasWarnedForCurrentBreach = false;
        lastWarningAtMs = 0L;
        speedMonitor.start();
        binding.monitoringButton.setText(R.string.stop_monitoring);
    }

    private void stopMonitoring() {
        speedMonitor.stop();
        binding.monitoringButton.setText(R.string.start_monitoring);
    }

    private void showPermissionDeniedState() {
        binding.monitoringButton.setText(R.string.start_monitoring);
        boolean canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_FINE_LOCATION)
                || ActivityCompat.shouldShowRequestPermissionRationale(this, Manifest.permission.ACCESS_COARSE_LOCATION);
        if (!canAskAgain && !speedMonitor.hasLocationPermission()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.location_permission_title)
                    .setMessage(R.string.location_permission_denied_settings)
                    .setPositiveButton(R.string.open_settings, (d, w) -> openAppSettings())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        } else {
            Toast.makeText(this, R.string.location_permission_needed_toast, Toast.LENGTH_SHORT).show();
        }
        binding.statusMessage.setText(R.string.speed_status_permission_needed);
        renderReading(SpeedMonitor.Reading.permissionNeeded(speedMonitor.getLimitKmh()));
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void renderReading(@NonNull SpeedMonitor.Reading reading) {
        if (binding == null) return;
        binding.speedLimitValue.setText(getString(R.string.speed_limit_value, reading.limitKmh));
        binding.currentSpeedValue.setText(reading.speedKmh == null ? "--" : String.valueOf(Math.round(reading.speedKmh)));

        int statusText;
        int statusColor;
        switch (reading.status) {
            case SAFE: statusText = R.string.speed_status_safe; statusColor = R.color.safety_green_dark; break;
            case OVER_LIMIT: statusText = R.string.speed_status_slow_down; statusColor = R.color.emergency_red_dark; break;
            case GPS_WEAK: statusText = R.string.speed_status_gps_weak; statusColor = R.color.warning_amber_dark; break;
            case WAITING_FOR_GPS: statusText = R.string.speed_status_waiting_gps; statusColor = R.color.warning_amber_dark; break;
            case LOCATION_DISABLED: statusText = R.string.speed_status_location_disabled; statusColor = R.color.emergency_red_dark; break;
            case GPS_UNAVAILABLE: statusText = R.string.speed_status_gps_unavailable; statusColor = R.color.emergency_red_dark; break;
            case NO_PERMISSION: statusText = R.string.speed_status_permission_needed; statusColor = R.color.warning_amber_dark; break;
            case IDLE:
            default: statusText = R.string.speed_status_idle; statusColor = R.color.ink_secondary; break;
        }
        binding.speedStatusValue.setText(statusText);
        binding.speedStatusValue.setTextColor(ContextCompat.getColor(this, statusColor));
        binding.gpsSignalValue.setText(gpsSignalLabel(reading));
        binding.lastUpdateValue.setText(lastUpdateLabel(reading));
        binding.statusMessage.setText(statusMessage(reading));

        if (reading.status == SpeedMonitor.Status.OVER_LIMIT && reading.reliable) {
            maybeSpeakWarning();
        } else if (reading.status == SpeedMonitor.Status.SAFE) {
            hasWarnedForCurrentBreach = false;
        }
    }

    private int gpsSignalLabel(@NonNull SpeedMonitor.Reading reading) {
        switch (reading.status) {
            case SAFE:
            case OVER_LIMIT: return R.string.gps_signal_good;
            case GPS_WEAK: return R.string.gps_signal_weak;
            case WAITING_FOR_GPS: return R.string.gps_signal_waiting;
            case LOCATION_DISABLED: return R.string.gps_signal_off;
            case GPS_UNAVAILABLE: return R.string.gps_signal_unavailable;
            case NO_PERMISSION: return R.string.gps_signal_permission;
            case IDLE:
            default: return R.string.gps_signal_not_monitoring;
        }
    }

    private String lastUpdateLabel(@NonNull SpeedMonitor.Reading reading) {
        if (reading.lastFixWallClockMs <= 0L) return getString(R.string.speed_last_update_none);
        String time = DateFormat.getTimeInstance(DateFormat.MEDIUM).format(new Date(reading.lastFixWallClockMs));
        return reading.stale ? getString(R.string.speed_last_update_stale, time) : getString(R.string.speed_last_update_value, time);
    }

    private int statusMessage(@NonNull SpeedMonitor.Reading reading) {
        switch (reading.status) {
            case SAFE: return R.string.speed_message_safe;
            case OVER_LIMIT: return R.string.speed_message_over_limit;
            case GPS_WEAK: return R.string.speed_message_gps_weak;
            case WAITING_FOR_GPS: return reading.stale ? R.string.speed_message_stale : R.string.speed_message_waiting;
            case LOCATION_DISABLED: return R.string.speed_message_location_disabled;
            case GPS_UNAVAILABLE: return R.string.speed_message_gps_unavailable;
            case NO_PERMISSION: return R.string.speed_message_permission;
            case IDLE:
            default: return R.string.speed_message_idle;
        }
    }

    private void maybeSpeakWarning() {
        if (!voiceEnabled) return;
        long now = System.currentTimeMillis();
        if (hasWarnedForCurrentBreach && (now - lastWarningAtMs) < WARNING_COOLDOWN_MS) return;
        if (!ttsReady || textToSpeech == null) {
            if (!hasWarnedForCurrentBreach) Toast.makeText(this, R.string.voice_unavailable_toast, Toast.LENGTH_SHORT).show();
            hasWarnedForCurrentBreach = true;
            lastWarningAtMs = now;
            return;
        }
        int result = textToSpeech.speak(getString(R.string.speed_voice_warning), TextToSpeech.QUEUE_FLUSH, null, "speed-warning");
        if (result != TextToSpeech.SUCCESS && !hasWarnedForCurrentBreach) {
            Toast.makeText(this, R.string.voice_unavailable_toast, Toast.LENGTH_SHORT).show();
        }
        hasWarnedForCurrentBreach = true;
        lastWarningAtMs = now;
    }

    private void applyLimit(int limitKmh) {
        int sanitized = SpeedLimitPreference.sanitize(limitKmh);
        preferences.edit().putInt(SpeedLimitPreference.KEY_SPEED_LIMIT_KMH, sanitized).apply();
        speedMonitor.setLimitKmh(sanitized);
        binding.speedLimitValue.setText(getString(R.string.speed_limit_value, sanitized));
        hasWarnedForCurrentBreach = false;
        syncLimitChips(sanitized);
    }

    private void syncLimitChips(int limitKmh) {
        int chipId = chipForLimit(limitKmh);
        if (chipId != View.NO_ID && binding.speedLimitChipGroup.getCheckedChipId() != chipId) {
            binding.speedLimitChipGroup.check(chipId);
        } else if (chipId == View.NO_ID && binding.speedLimitChipGroup.getCheckedChipId() != R.id.limit_custom_chip) {
            binding.speedLimitChipGroup.check(R.id.limit_custom_chip);
        }
    }

    private int chipForLimit(int limitKmh) {
        if (limitKmh == 30) return R.id.limit_30_chip;
        if (limitKmh == 40) return R.id.limit_40_chip;
        if (limitKmh == 50) return R.id.limit_50_chip;
        if (limitKmh == 60) return R.id.limit_60_chip;
        if (limitKmh == 80) return R.id.limit_80_chip;
        return View.NO_ID;
    }

    @Nullable
    private Integer limitForChip(int id) {
        if (id == R.id.limit_30_chip) return 30;
        if (id == R.id.limit_40_chip) return 40;
        if (id == R.id.limit_50_chip) return 50;
        if (id == R.id.limit_60_chip) return 60;
        if (id == R.id.limit_80_chip) return 80;
        return null;
    }

    private void showCustomLimitDialog() {
        final TextInputEditText input = new TextInputEditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.custom_limit_hint);
        int margin = getResources().getDimensionPixelSize(R.dimen.spacing_l);
        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        android.widget.FrameLayout.LayoutParams params = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = margin; params.rightMargin = margin; params.topMargin = margin / 2;
        input.setLayoutParams(params);
        container.addView(input);

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.custom_limit_title)
                .setMessage(R.string.custom_limit_message)
                .setView(container)
                .setPositiveButton(R.string.save_limit, (d, w) -> {
                    String value = input.getText() == null ? "" : input.getText().toString().trim();
                    try {
                        applyLimit(Integer.parseInt(value));
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, R.string.custom_limit_invalid, Toast.LENGTH_SHORT).show();
                        syncLimitChips(speedMonitor.getLimitKmh());
                    }
                })
                .setNegativeButton(android.R.string.cancel, (d, w) -> syncLimitChips(speedMonitor.getLimitKmh()))
                .setOnCancelListener(d -> syncLimitChips(speedMonitor.getLimitKmh()))
                .show();
    }
}
