package com.roadguard360.app.ui.alerts;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.adapters.NearbyHazardAdapter;
import com.roadguard360.app.data.HazardRepository;
import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.databinding.ActivityRoadAlertsBinding;
import com.roadguard360.app.models.AlertRadiusPreference;
import com.roadguard360.app.models.NearbyHazard;
import com.roadguard360.app.models.VerificationStatus;
import com.roadguard360.app.services.HazardAlertCooldown;
import com.roadguard360.app.services.HazardProximity;
import com.roadguard360.app.services.LocationPermissionController;
import com.roadguard360.app.services.RidingSessionGate;
import com.roadguard360.app.services.SpeedMonitor;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class RoadAlertsActivity extends AppCompatActivity {

    private static final long TTS_COOLDOWN_MS = 20_000L;

    private ActivityRoadAlertsBinding binding;
    private HazardRepository hazardRepository;
    private SpeedMonitor speedMonitor;
    private LocationPermissionController permissionController;
    private NearbyHazardAdapter adapter;
    private SharedPreferences preferences;

    private final HazardAlertCooldown cooldown = new HazardAlertCooldown();
    private final List<SavedHazard> allHazards = new ArrayList<>();

    @Nullable private SpeedMonitor.Reading latestReading;
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean voiceEnabled = true;
    private boolean monitoringRequested;
    private boolean awaitingRidingGate;
    private long lastSpokenAtMs;
    private long lastAnnouncedHazardId = -1L;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RidingSessionGate.ensureUnlocked(this)) {
            awaitingRidingGate = true;
            return;
        }
        binding = ActivityRoadAlertsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.roadAlertsToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.roadAlertsToolbar.setNavigationOnClickListener(v -> finish());

        RoadGuardApplication app = (RoadGuardApplication) getApplicationContext();
        hazardRepository = app.hazardRepository();
        preferences = getSharedPreferences(AlertRadiusPreference.PREFS_NAME, MODE_PRIVATE);

        speedMonitor = new SpeedMonitor(this);
        permissionController = new LocationPermissionController(
                this,
                this::startMonitoring,
                this::showPermissionDenied,
                R.string.road_alerts_permission_rationale,
                R.string.road_alerts_permission_denied_settings,
                R.string.road_alerts_permission_needed_toast);

        adapter = new NearbyHazardAdapter();
        binding.nearbyHazardsList.setLayoutManager(new LinearLayoutManager(this));
        binding.nearbyHazardsList.setAdapter(adapter);
        binding.nearbyHazardsList.setNestedScrollingEnabled(false);

        binding.radiusChipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int radius = radiusForChip(checkedIds.get(0));
            preferences.edit().putInt(AlertRadiusPreference.KEY_ALERT_RADIUS_M, radius).apply();
            render();
        });
        syncRadiusChips(getSelectedRadius());

        binding.voiceWarningSwitch.setOnCheckedChangeListener((button, isChecked) -> {
            voiceEnabled = isChecked;
            if (!isChecked && textToSpeech != null) {
                textToSpeech.stop();
            }
        });

        binding.monitoringButton.setOnClickListener(v -> {
            if (monitoringRequested && speedMonitor.isMonitoring()) {
                stopMonitoring(true);
            } else {
                monitoringRequested = true;
                permissionController.request();
            }
        });
        binding.refreshButton.setOnClickListener(v -> {
            if (speedMonitor.isMonitoring()) {
                speedMonitor.start(); // no-op when already monitoring
            }
            render();
            Toast.makeText(this, R.string.refresh_alerts, Toast.LENGTH_SHORT).show();
        });

        hazardRepository.observeHazards().observe(this, hazards -> {
            allHazards.clear();
            if (hazards != null) {
                allHazards.addAll(hazards);
            }
            retainCooldownIds();
            render();
        });
        speedMonitor.reading().observe(this, reading -> {
            latestReading = reading;
            render();
        });

        initTextToSpeech();
        render();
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
            stopMonitoring(false);
            binding.locationMessage.setText(R.string.road_alerts_stopped_left_screen);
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
                    int us = textToSpeech.setLanguage(Locale.US);
                    ttsReady = us != TextToSpeech.LANG_MISSING_DATA && us != TextToSpeech.LANG_NOT_SUPPORTED;
                }
            }
        });
    }

    private void startMonitoring() {
        monitoringRequested = true;
        speedMonitor.start();
        binding.monitoringButton.setText(R.string.stop_alerts);
        render();
    }

    private void stopMonitoring(boolean userInitiated) {
        monitoringRequested = false;
        speedMonitor.stop();
        cooldown.clear();
        lastAnnouncedHazardId = -1L;
        lastSpokenAtMs = 0L;
        if (textToSpeech != null) textToSpeech.stop();
        binding.monitoringButton.setText(R.string.start_alerts);
        binding.warningBanner.setVisibility(View.GONE);
        if (userInitiated) {
            binding.locationStatusValue.setText(R.string.road_alerts_monitoring_off);
            binding.locationMessage.setText(R.string.road_alerts_monitoring_hint);
            binding.lastCheckValue.setText(R.string.road_alerts_last_check_none);
        }
        render();
    }

    private void showPermissionDenied() {
        monitoringRequested = false;
        binding.monitoringButton.setText(R.string.start_alerts);
        binding.locationStatusValue.setText(R.string.speed_status_permission_needed);
        binding.locationMessage.setText(R.string.road_alerts_location_permission);
        binding.warningBanner.setVisibility(View.GONE);
        render();
    }

    private void render() {
        if (binding == null) return;

        int radius = getSelectedRadius();
        SpeedMonitor.Reading reading = latestReading;
        boolean hasPermission = permissionController.hasPermission();
        boolean hasLocation = reading != null && reading.positionUsable
                && reading.latitude != null && reading.longitude != null;
        boolean monitoring = speedMonitor.isMonitoring();

        binding.monitoringButton.setText(monitoring ? R.string.stop_alerts : R.string.start_alerts);
        renderLocationStatus(reading, hasPermission, monitoring);

        List<NearbyHazard> nearby = Collections.emptyList();
        if (hasLocation) {
            long now = System.currentTimeMillis();
            nearby = HazardProximity.findNearby(
                    allHazards,
                    reading.latitude,
                    reading.longitude,
                    radius,
                    now);
            String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(now));
            binding.lastCheckValue.setText(getString(R.string.road_alerts_last_check_value, time));
        } else if (!monitoring) {
            binding.lastCheckValue.setText(R.string.road_alerts_last_check_none);
        }

        binding.nearbyCountValue.setText(String.valueOf(nearby.size()));
        adapter.submitList(nearby);
        updateEmptyState(nearby, hasLocation, monitoring, hasPermission);

        if (monitoring && hasLocation) {
            maybeWarn(nearby, radius);
        } else {
            binding.warningBanner.setVisibility(View.GONE);
        }
    }

    private void renderLocationStatus(@Nullable SpeedMonitor.Reading reading,
                                      boolean hasPermission,
                                      boolean monitoring) {
        if (!hasPermission) {
            binding.locationStatusValue.setText(R.string.speed_status_permission_needed);
            binding.locationMessage.setText(R.string.road_alerts_location_permission);
            return;
        }
        if (!monitoring) {
            binding.locationStatusValue.setText(R.string.road_alerts_monitoring_off);
            binding.locationMessage.setText(R.string.road_alerts_monitoring_hint);
            return;
        }
        if (reading == null) {
            binding.locationStatusValue.setText(R.string.speed_status_waiting_gps);
            binding.locationMessage.setText(R.string.road_alerts_location_waiting);
            return;
        }
        switch (reading.status) {
            case LOCATION_DISABLED:
                binding.locationStatusValue.setText(R.string.speed_status_location_disabled);
                binding.locationMessage.setText(R.string.road_alerts_location_disabled);
                break;
            case GPS_UNAVAILABLE:
                binding.locationStatusValue.setText(R.string.speed_status_gps_unavailable);
                binding.locationMessage.setText(R.string.road_alerts_location_unavailable);
                break;
            case NO_PERMISSION:
                binding.locationStatusValue.setText(R.string.speed_status_permission_needed);
                binding.locationMessage.setText(R.string.road_alerts_location_permission);
                break;
            case GPS_WEAK:
                binding.locationStatusValue.setText(R.string.speed_status_gps_weak);
                binding.locationMessage.setText(R.string.road_alerts_location_weak);
                break;
            case WAITING_FOR_GPS:
                binding.locationStatusValue.setText(R.string.speed_status_waiting_gps);
                binding.locationMessage.setText(reading.stale
                        ? R.string.road_alerts_location_stale
                        : R.string.road_alerts_location_waiting);
                break;
            case SAFE:
            case OVER_LIMIT:
            case IDLE:
            default:
                if (reading.positionUsable) {
                    binding.locationStatusValue.setText(R.string.gps_signal_good);
                    binding.locationMessage.setText(R.string.road_alerts_location_ready);
                } else {
                    binding.locationStatusValue.setText(R.string.speed_status_waiting_gps);
                    binding.locationMessage.setText(R.string.road_alerts_location_waiting);
                }
                break;
        }
    }

    private void updateEmptyState(@NonNull List<NearbyHazard> nearby,
                                  boolean hasLocation,
                                  boolean monitoring,
                                  boolean hasPermission) {
        boolean showEmpty = nearby.isEmpty();
        binding.emptyState.setVisibility(showEmpty ? View.VISIBLE : View.GONE);
        binding.nearbyHazardsList.setVisibility(showEmpty ? View.GONE : View.VISIBLE);
        if (!showEmpty) return;

        if (!hasPermission) {
            binding.emptyTitle.setText(R.string.road_alerts_empty_title);
            binding.emptyBody.setText(R.string.road_alerts_location_permission);
        } else if (monitoring && !hasLocation) {
            binding.emptyTitle.setText(R.string.road_alerts_empty_title);
            binding.emptyBody.setText(R.string.road_alerts_empty_waiting);
        } else if (allHazards.isEmpty()) {
            binding.emptyTitle.setText(R.string.road_alerts_empty_title);
            binding.emptyBody.setText(R.string.road_alerts_empty_no_saved);
        } else {
            binding.emptyTitle.setText(R.string.road_alerts_empty_title);
            binding.emptyBody.setText(R.string.road_alerts_empty_body);
        }
    }

    private void maybeWarn(@NonNull List<NearbyHazard> nearby, int radius) {
        if (nearby.isEmpty()) {
            binding.warningBanner.setVisibility(View.GONE);
            // Keep cooldown state for hazards we moved away from.
            for (SavedHazard hazard : allHazards) {
                cooldown.check(hazard.id, Float.MAX_VALUE, radius, System.currentTimeMillis());
            }
            return;
        }

        NearbyHazard closest = nearby.get(0);
        long now = System.currentTimeMillis();
        boolean anyNew = false;
        NearbyHazard speakCandidate = null;

        for (NearbyHazard hazard : nearby) {
            boolean shouldWarn = cooldown.check(hazard.hazard.id, hazard.distanceM, radius, now);
            if (shouldWarn) {
                anyNew = true;
                if (speakCandidate == null || hazard.distanceM < speakCandidate.distanceM) {
                    speakCandidate = hazard;
                }
            }
        }
        // Also mark non-nearby saved hazards as outside so re-entry can trigger.
        Set<Long> nearbyIds = new HashSet<>();
        for (NearbyHazard hazard : nearby) nearbyIds.add(hazard.hazard.id);
        for (SavedHazard hazard : allHazards) {
            if (!nearbyIds.contains(hazard.id)) {
                cooldown.check(hazard.id, Float.MAX_VALUE, radius, now);
            }
        }

        binding.warningBanner.setVisibility(View.VISIBLE);
        binding.warningBannerTitle.setText(R.string.road_alerts_warning_title);
        if (nearby.size() == 1) {
            binding.warningBannerBody.setText(getString(
                    R.string.road_alerts_warning_body_single,
                    getString(closest.category.labelRes()),
                    Math.round(closest.distanceM)));
        } else {
            binding.warningBannerBody.setText(getString(
                    R.string.road_alerts_warning_body_multi,
                    nearby.size(),
                    getString(closest.category.labelRes()),
                    Math.round(closest.distanceM)));
        }

        if (speakCandidate != null) {
            speakHazard(speakCandidate, now, anyNew);
        } else if (closest.hazard.id != lastAnnouncedHazardId) {
            // No new trigger, but closest changed; keep visual only.
            lastAnnouncedHazardId = closest.hazard.id;
        }
    }

    private void speakHazard(@NonNull NearbyHazard hazard, long now, boolean newTrigger) {
        if (!voiceEnabled || !ttsReady || textToSpeech == null) return;
        boolean sameHazardRecently = hazard.hazard.id == lastAnnouncedHazardId
                && (now - lastSpokenAtMs) < TTS_COOLDOWN_MS;
        if (sameHazardRecently && !newTrigger) return;

        String categoryPhrase = spokenCategory(hazard.category);
        int template;
        if (hazard.verification == VerificationStatus.COMMUNITY_CONFIRMED) {
            template = R.string.road_alerts_tts_confirmed;
        } else if (hazard.verification == VerificationStatus.DISPUTED) {
            template = R.string.road_alerts_tts_disputed;
        } else {
            template = R.string.road_alerts_tts_unverified;
        }
        String message = getString(template, categoryPhrase);
        textToSpeech.speak(message, TextToSpeech.QUEUE_FLUSH, null,
                "hazard-" + hazard.hazard.id + "-" + now);
        lastSpokenAtMs = now;
        lastAnnouncedHazardId = hazard.hazard.id;
    }

    private String spokenCategory(@NonNull com.roadguard360.app.models.HazardCategory category) {
        switch (category) {
            case POTHOLE: return getString(R.string.road_alerts_tts_pothole);
            case DAMAGED_ROAD: return getString(R.string.road_alerts_tts_damaged_road);
            case DANGEROUS_TURN: return getString(R.string.road_alerts_tts_dangerous_turn);
            case POOR_LIGHTING: return getString(R.string.road_alerts_tts_poor_lighting);
            case OBSTACLE: return getString(R.string.road_alerts_tts_obstacle);
            case OTHER:
            default: return getString(R.string.road_alerts_tts_other);
        }
    }

    private void retainCooldownIds() {
        Set<Long> ids = new HashSet<>();
        for (SavedHazard hazard : allHazards) ids.add(hazard.id);
        cooldown.retainAll(ids);
    }

    private int getSelectedRadius() {
        return AlertRadiusPreference.sanitize(
                preferences.getInt(AlertRadiusPreference.KEY_ALERT_RADIUS_M,
                        AlertRadiusPreference.DEFAULT_RADIUS_M));
    }

    private void syncRadiusChips(int radiusM) {
        int chipId;
        switch (radiusM) {
            case 100: chipId = R.id.radius_100_chip; break;
            case 300: chipId = R.id.radius_300_chip; break;
            case 500: chipId = R.id.radius_500_chip; break;
            case 150:
            default: chipId = R.id.radius_150_chip; break;
        }
        if (binding.radiusChipGroup.getCheckedChipId() != chipId) {
            binding.radiusChipGroup.check(chipId);
        }
    }

    private int radiusForChip(int chipId) {
        if (chipId == R.id.radius_100_chip) return 100;
        if (chipId == R.id.radius_300_chip) return 300;
        if (chipId == R.id.radius_500_chip) return 500;
        return 150;
    }
}
