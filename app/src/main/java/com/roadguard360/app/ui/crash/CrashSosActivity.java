package com.roadguard360.app.ui.crash;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.NumberPicker;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.data.EmergencyContactRepository;
import com.roadguard360.app.database.entity.CrashEvent;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.database.entity.UserSafetyProfile;
import com.roadguard360.app.databinding.ActivityCrashSosBinding;
import com.roadguard360.app.services.crash.CrashDetectionManager;
import com.roadguard360.app.services.crash.CrashPreferences;
import com.roadguard360.app.services.crash.CrashSignalEvaluator;
import com.roadguard360.app.services.crash.EmergencyMessageBuilder;
import com.roadguard360.app.ui.contacts.EmergencyContactsActivity;

import java.util.List;
import java.util.Locale;

/**
 * Crash detection confirmation + SOS action screen.
 * No automatic SMS/calls. User confirms dial/SMS actions in external apps.
 */
public final class CrashSosActivity extends AppCompatActivity implements CrashDetectionManager.Listener {

    static final long CURRENT_LOCATION_MAX_AGE_MS = 30_000L;
    static final long LAST_KNOWN_MAX_AGE_MS = 15 * 60_000L;

    private static final String KEY_ALERT_ACTIVE = "alertActive";
    private static final String KEY_ACTION_TAKEN = "actionTaken";
    private static final String KEY_REMAINING_MS = "remainingMs";
    private static final String KEY_EVENT_ID = "eventId";
    private static final String KEY_EVENT_CREATED_AT = "eventCreatedAt";
    private static final String KEY_EVENT_OUTCOME = "eventOutcome";
    private static final String KEY_EVENT_NOTE = "eventNote";
    private static final String KEY_EVENT_PEAK_ACC = "eventPeakAcc";
    private static final String KEY_EVENT_PEAK_ROT = "eventPeakRot";
    private static final String KEY_EVENT_LAT = "eventLat";
    private static final String KEY_EVENT_LON = "eventLon";
    private static final String KEY_EVENT_LOC_TIME = "eventLocTime";
    private static final String KEY_EVENT_USED_LAST_KNOWN = "eventUsedLastKnown";

    private ActivityCrashSosBinding binding;
    private RoadGuardApplication app;
    private CrashDetectionManager crashDetectionManager;
    private CrashPreferences crashPreferences;
    private LocationManager locationManager;
    private LocationListener locationListener;
    @Nullable private CountDownTimer countDownTimer;
    @Nullable private CrashEvent activeEvent;
    @Nullable private Location currentLocation;
    @Nullable private Location lastKnownLocation;
    @Nullable private String cachedPrimaryPhone;
    @Nullable private String cachedPrimaryName;
    @Nullable private String cachedRiderName;
    private boolean alertActive;
    private boolean actionTaken;
    private long remainingMs;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                updateLocationState();
                startLocationUpdates();
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCrashSosBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setSupportActionBar(binding.crashToolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        binding.crashToolbar.setNavigationOnClickListener(v -> finish());

        app = (RoadGuardApplication) getApplicationContext();
        crashDetectionManager = app.crashDetectionManager();
        crashPreferences = new CrashPreferences(this);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        binding.crashMonitoringSwitch.setChecked(crashPreferences.isEnabled());
        binding.crashMonitoringSwitch.setOnCheckedChangeListener((b, checked) -> {
            crashPreferences.setEnabled(checked);
            syncMonitoringState();
        });
        binding.simulateCrashButton.setOnClickListener(v -> triggerTestAlert());
        binding.imSafeButton.setOnClickListener(v -> markSafe());
        binding.sendSosButton.setOnClickListener(v -> openSmsComposer());
        binding.callContactButton.setOnClickListener(v -> openDialerForPrimaryContact());
        binding.callEmergencyButton.setOnClickListener(v -> openDialer("112"));
        binding.countdownSettingButton.setOnClickListener(v -> showCountdownSettings());
        binding.startSosButton.setOnClickListener(v -> startManualSosCountdown());
        binding.manageContactsButton.setOnClickListener(v ->
                startActivity(new Intent(this, EmergencyContactsActivity.class)));
        binding.locationStatusText.setOnClickListener(v -> requestLocationPermissionIfNeeded());
        binding.openAppSettingsButton.setOnClickListener(v -> openAppSettings());
        updateCountdownSettingLabel();

        crashDetectionManager.state().observe(this, state -> {
            if (state != null) binding.sensorStatusText.setText(state.message);
        });
        app.emergencyContactRepository().observeAll().observe(this, this::onContactsChanged);
        app.safetyProfileRepository().observeProfile().observe(this, this::onProfileChanged);

        if (savedInstanceState != null) {
            restoreAlertState(savedInstanceState);
        } else {
            updateLocationState();
            renderIdleState();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(KEY_ALERT_ACTIVE, alertActive);
        outState.putBoolean(KEY_ACTION_TAKEN, actionTaken);
        outState.putLong(KEY_REMAINING_MS, remainingMs);
        if (activeEvent == null) return;
        outState.putLong(KEY_EVENT_ID, activeEvent.id);
        outState.putLong(KEY_EVENT_CREATED_AT, activeEvent.createdAt);
        outState.putString(KEY_EVENT_OUTCOME, activeEvent.outcome);
        outState.putString(KEY_EVENT_NOTE, activeEvent.note);
        outState.putFloat(KEY_EVENT_PEAK_ACC, activeEvent.peakAccelerationMps2);
        outState.putFloat(KEY_EVENT_PEAK_ROT, activeEvent.peakRotationRadPerSec);
        outState.putBoolean(KEY_EVENT_USED_LAST_KNOWN, activeEvent.usedLastKnownLocation);
        if (activeEvent.latitude != null && activeEvent.longitude != null) {
            outState.putDouble(KEY_EVENT_LAT, activeEvent.latitude);
            outState.putDouble(KEY_EVENT_LON, activeEvent.longitude);
            outState.putLong(KEY_EVENT_LOC_TIME, activeEvent.locationTimestampMs);
        }
    }

    private void restoreAlertState(@NonNull Bundle saved) {
        alertActive = saved.getBoolean(KEY_ALERT_ACTIVE, false);
        actionTaken = saved.getBoolean(KEY_ACTION_TAKEN, false);
        if (!alertActive) {
            updateLocationState();
            renderIdleState();
            return;
        }
        CrashEvent event = new CrashEvent();
        event.id = saved.getLong(KEY_EVENT_ID, 0L);
        event.createdAt = saved.getLong(KEY_EVENT_CREATED_AT, System.currentTimeMillis());
        event.outcome = saved.getString(KEY_EVENT_OUTCOME, CrashEvent.OUTCOME_PENDING);
        event.note = saved.getString(KEY_EVENT_NOTE, "");
        event.peakAccelerationMps2 = saved.getFloat(KEY_EVENT_PEAK_ACC, 0f);
        event.peakRotationRadPerSec = saved.getFloat(KEY_EVENT_PEAK_ROT, 0f);
        event.usedLastKnownLocation = saved.getBoolean(KEY_EVENT_USED_LAST_KNOWN, false);
        if (saved.containsKey(KEY_EVENT_LAT) && saved.containsKey(KEY_EVENT_LON)) {
            event.latitude = saved.getDouble(KEY_EVENT_LAT);
            event.longitude = saved.getDouble(KEY_EVENT_LON);
            event.locationTimestampMs = saved.getLong(KEY_EVENT_LOC_TIME, 0L);
        }
        activeEvent = event;
        binding.crashStatusText.setText(R.string.crash_status_detected);
        binding.crashActionsCard.setVisibility(View.VISIBLE);
        updateMessagePreview();
        long remaining = saved.getLong(KEY_REMAINING_MS, 0L);
        if (remaining <= 0L) {
            onCountdownExpired();
        } else {
            startCountdown(remaining);
        }
    }

    private void onProfileChanged(@Nullable UserSafetyProfile profile) {
        cachedRiderName = profile == null ? null : profile.displayName;
        updateMessagePreview();
    }

    @Override
    protected void onStart() {
        super.onStart();
        crashDetectionManager.setListener(this);
        updateLocationState();
        if (hasLocationPermission()) startLocationUpdates();
        syncMonitoringState();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (crashDetectionManager != null) {
            crashDetectionManager.setListener(null);
            crashDetectionManager.stop();
        }
        stopLocationUpdates();
        // Countdown is intentionally kept alive while the Activity instance exists;
        // rotation is restored from onSaveInstanceState in onCreate.
    }

    @Override
    protected void onDestroy() {
        cancelCountdown();
        super.onDestroy();
    }

    private void syncMonitoringState() {
        boolean enabled = crashPreferences.isEnabled();
        binding.monitoringStatusText.setText(enabled ? R.string.crash_monitoring_on : R.string.crash_monitoring_off);
        if (enabled) {
            boolean started = crashDetectionManager.start();
            if (!started) binding.monitoringStatusText.setText(R.string.crash_sensor_unavailable);
        } else {
            crashDetectionManager.stop();
        }
    }

    @Override
    public void onCrashCandidate(@NonNull CrashSignalEvaluator.Decision decision) {
        runOnUiThread(() -> showCrashCandidate(decision, false, false));
    }

    private void triggerTestAlert() {
        CrashSignalEvaluator.Decision decision = new CrashSignalEvaluator.Decision(true, "test-simulated",
                new CrashSignalEvaluator.SensorSnapshot(0f, 0f, 0f));
        showCrashCandidate(decision, true, false);
    }

    private void startManualSosCountdown() {
        if (alertActive) return;
        if (cachedPrimaryPhone == null || cachedPrimaryPhone.trim().isEmpty()) {
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.crash_sos_contacts_required_title)
                    .setMessage(R.string.crash_sos_contacts_required_body)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.emergency_contacts_manage, (dialog, which) ->
                            startActivity(new Intent(this, EmergencyContactsActivity.class)))
                    .show();
            return;
        }
        CrashSignalEvaluator.Decision decision = new CrashSignalEvaluator.Decision(true, "manual-sos",
                new CrashSignalEvaluator.SensorSnapshot(0f, 0f, 0f));
        showCrashCandidate(decision, false, true);
    }

    private void showCountdownSettings() {
        NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(5);
        picker.setMaxValue(60);
        picker.setValue(crashPreferences.getCountdownSeconds());
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.crash_countdown_setting_title)
                .setView(picker)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.crash_countdown_setting_save, (dialog, which) -> {
                    crashPreferences.setCountdownSeconds(picker.getValue());
                    updateCountdownSettingLabel();
                })
                .show();
    }

    private void updateCountdownSettingLabel() {
        binding.countdownSettingButton.setText(getString(
                R.string.crash_countdown_setting_value, crashPreferences.getCountdownSeconds()));
    }

    private void showCrashCandidate(@NonNull CrashSignalEvaluator.Decision decision,
                                    boolean test, boolean manual) {
        if (alertActive) return;
        alertActive = true;
        actionTaken = false;
        binding.startSosButton.setEnabled(false);
        cancelCountdown();

        CrashEvent event = new CrashEvent();
        event.createdAt = System.currentTimeMillis();
        event.outcome = CrashEvent.OUTCOME_PENDING;
        event.peakAccelerationMps2 = decision.snapshot == null ? 0f : decision.snapshot.accelerationMps2;
        event.peakRotationRadPerSec = decision.snapshot == null ? 0f : decision.snapshot.rotationRadPerSec;
        Location chosen = chooseLocationForMessage();
        event.usedLastKnownLocation = chosen != null && chosen != currentLocation;
        if (chosen != null) {
            event.latitude = chosen.getLatitude();
            event.longitude = chosen.getLongitude();
            event.locationTimestampMs = chosen.getTime();
        }
        event.note = test ? "Simulated test alert from Crash/SOS screen."
                : manual ? getString(R.string.crash_sos_manual_started)
                : "Possible crash candidate (" + decision.reason + ").";
        activeEvent = event;
        app.crashEventRepository().insert(event, result -> {
            if (result != null && result.value() != null) {
                long id = result.value();
                event.id = id;
                // If rotation replaced the Activity before insert completed, keep the
                // restored event usable for outcome updates.
                if (activeEvent != null && activeEvent.id == 0L) activeEvent.id = id;
            }
        });

        binding.crashStatusText.setText(test ? R.string.crash_test_note
                : manual ? R.string.crash_sos_manual_started : R.string.crash_status_detected);
        binding.crashActionsCard.setVisibility(View.VISIBLE);
        updateMessagePreview();

        int seconds = crashPreferences.getCountdownSeconds();
        startCountdown(seconds * 1000L);
        Toast.makeText(this, manual ? R.string.crash_sos_manual_started
                : R.string.crash_status_detected, Toast.LENGTH_SHORT).show();
    }

    private void startCountdown(long durationMs) {
        cancelCountdown();
        remainingMs = durationMs;
        countDownTimer = new CountDownTimer(durationMs, 1000L) {
            @Override public void onTick(long millisUntilFinished) {
                remainingMs = millisUntilFinished;
                long sec = Math.max(1L, (millisUntilFinished + 999L) / 1000L);
                binding.countdownText.setText(getString(R.string.crash_countdown_seconds, sec));
            }
            @Override public void onFinish() {
                remainingMs = 0L;
                if (!actionTaken) onCountdownExpired();
            }
        }.start();
    }

    private void onCountdownExpired() {
        if (activeEvent != null) {
            activeEvent.outcome = CrashEvent.OUTCOME_COUNTDOWN_EXPIRED;
            app.crashEventRepository().update(activeEvent, null);
        }
        binding.crashStatusText.setText(R.string.crash_status_detected);
        binding.countdownText.setText(R.string.crash_sos_countdown_finished);
        binding.sendSosButton.requestFocus();
    }

    private void markSafe() {
        actionTaken = true;
        cancelCountdown();
        if (activeEvent != null) {
            activeEvent.outcome = CrashEvent.OUTCOME_CANCELLED_SAFE;
            app.crashEventRepository().update(activeEvent, null);
        }
        alertActive = false;
        binding.crashStatusText.setText(R.string.crash_result_safe);
        renderIdleState();
    }

    private void openSmsComposer() {
        if (!EmergencyContactRepository.isValidPhone(cachedPrimaryPhone)) {
            Toast.makeText(this, R.string.crash_result_invalid_contact, Toast.LENGTH_LONG).show();
            return;
        }
        actionTaken = true;
        cancelCountdown();
        String phone = EmergencyContactRepository.normalizePhone(cachedPrimaryPhone);
        String message = buildCurrentMessage();
        String uriString = "smsto:" + Uri.encode(phone);
        Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse(uriString));
        intent.putExtra("sms_body", message);
        try {
            startActivity(intent);
            recordOutcome(CrashEvent.OUTCOME_SOS_SMS_OPENED, R.string.crash_result_opened_sms);
        } catch (ActivityNotFoundException e) {
            recordOutcome(CrashEvent.OUTCOME_FAILED, R.string.crash_result_no_sms_app);
        }
    }

    private void openDialerForPrimaryContact() {
        if (!EmergencyContactRepository.isValidPhone(cachedPrimaryPhone)) {
            Toast.makeText(this, R.string.crash_result_invalid_contact, Toast.LENGTH_LONG).show();
            return;
        }
        openDialer(EmergencyContactRepository.normalizePhone(cachedPrimaryPhone));
    }

    private void openDialer(@NonNull String phone) {
        actionTaken = true;
        cancelCountdown();
        Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(phone)));
        try {
            startActivity(intent);
            recordOutcome(CrashEvent.OUTCOME_CALL_OPENED, R.string.crash_result_opened_dialer);
        } catch (ActivityNotFoundException e) {
            recordOutcome(CrashEvent.OUTCOME_FAILED, R.string.crash_result_no_dialer);
        }
    }

    private void recordOutcome(String outcome, int messageRes) {
        if (activeEvent != null) {
            activeEvent.outcome = outcome;
            Location chosen = chooseLocationForMessage();
            activeEvent.usedLastKnownLocation = chosen != null && chosen != currentLocation;
            if (chosen != null) {
                activeEvent.latitude = chosen.getLatitude();
                activeEvent.longitude = chosen.getLongitude();
                activeEvent.locationTimestampMs = chosen.getTime();
            }
            app.crashEventRepository().update(activeEvent, null);
        }
        alertActive = false;
        binding.crashStatusText.setText(messageRes);
        Toast.makeText(this, messageRes, Toast.LENGTH_SHORT).show();
        renderIdleState();
    }

    private void renderIdleState() {
        if (alertActive) return;
        binding.crashActionsCard.setVisibility(View.GONE);
        binding.startSosButton.setEnabled(true);
        binding.countdownText.setText(R.string.crash_status_idle);
        binding.messagePreviewText.setText(buildCurrentMessage());
        updateLocationState();
    }

    private void updateMessagePreview() { binding.messagePreviewText.setText(buildCurrentMessage()); }

    private String buildCurrentMessage() {
        Location chosen = chooseLocationForMessage();
        boolean lastKnown = chosen != null && chosen != currentLocation;
        return EmergencyMessageBuilder.buildSosMessage(cachedRiderName, chosen, lastKnown);
    }

    @Nullable
    private Location chooseLocationForMessage() {
        if (isFresh(currentLocation, CURRENT_LOCATION_MAX_AGE_MS)) return currentLocation;
        if (isFresh(lastKnownLocation, LAST_KNOWN_MAX_AGE_MS)) return lastKnownLocation;
        return null;
    }

    static boolean isFresh(@Nullable Location location, long maxAgeMs) {
        return location != null
                && com.roadguard360.app.services.crash.CrashSosLogic.isLocationFresh(
                        location.getTime(), System.currentTimeMillis(), maxAgeMs);
    }

    private void updateLocationState() {
        if (!hasLocationPermission()) {
            binding.locationStatusText.setText(R.string.location_permission_denied_settings);
            lastKnownLocation = null;
            currentLocation = null;
            updateMessagePreview();
            return;
        }
        lastKnownLocation = getBestLastKnownLocation();
        if (isFresh(currentLocation, CURRENT_LOCATION_MAX_AGE_MS)) {
            binding.locationStatusText.setText(getString(R.string.crash_location_current_value, formatLocation(currentLocation)));
        } else if (isFresh(lastKnownLocation, LAST_KNOWN_MAX_AGE_MS)) {
            binding.locationStatusText.setText(getString(R.string.crash_location_last_known_value, formatLocation(lastKnownLocation)));
        } else {
            binding.locationStatusText.setText(R.string.crash_location_unavailable);
        }
        updateMessagePreview();
    }

    private String formatLocation(@NonNull Location l) {
        return String.format(Locale.US, "%.5f, %.5f", l.getLatitude(), l.getLongitude());
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestLocationPermissionIfNeeded() {
        if (hasLocationPermission()) {
            updateLocationState();
            startLocationUpdates();
            return;
        }
        locationPermissionLauncher.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
    }

    private void startLocationUpdates() {
        // Explicit checks here keep the permission requirement visible at the call site.
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (locationManager == null) return;
        stopLocationUpdates();
        locationListener = location -> { if (location != null) { currentLocation = location; updateLocationState(); } };
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, locationListener, Looper.getMainLooper());
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000L, 0f, locationListener, Looper.getMainLooper());
            }
        } catch (Exception ignored) { }
    }

    private void stopLocationUpdates() {
        if (locationManager != null && locationListener != null) {
            try { locationManager.removeUpdates(locationListener); } catch (Exception ignored) { }
        }
        locationListener = null;
    }

    @Nullable
    private Location getBestLastKnownLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        if (locationManager == null) return null;
        Location best = null;
        try {
            for (String provider : locationManager.getProviders(true)) {
                Location l = locationManager.getLastKnownLocation(provider);
                if (l == null) continue;
                if (best == null || l.getTime() > best.getTime()) best = l;
            }
        } catch (Exception ignored) { }
        return best;
    }

    private void onContactsChanged(@Nullable List<EmergencyContact> contacts) {
        cachedPrimaryPhone = null;
        cachedPrimaryName = null;
        String text = getString(R.string.crash_no_contact);
        if (contacts != null) {
            EmergencyContact chosen = null;
            for (EmergencyContact c : contacts) {
                if (c == null) continue;
                if (c.isPrimary) { chosen = c; break; }
                if (chosen == null) chosen = c;
            }
            if (chosen != null) {
                cachedPrimaryPhone = chosen.phoneNumber;
                cachedPrimaryName = chosen.name;
                text = chosen.name + " (" + chosen.phoneNumber + ")" + (chosen.isPrimary ? " - " + getString(R.string.emergency_contact_primary_label) : "");
            }
        }
        binding.primaryContactText.setText(text);
        updateMessagePreview();
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        startActivity(intent);
    }

    private void cancelCountdown() {
        if (countDownTimer != null) { countDownTimer.cancel(); countDownTimer = null; }
    }
}
