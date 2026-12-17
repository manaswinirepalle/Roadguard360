package com.roadguard360.app.ui.home;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.adapters.FeatureGridSpacingDecoration;
import com.roadguard360.app.adapters.SafetyFeatureAdapter;
import com.roadguard360.app.data.OfflinePackRepository;
import com.roadguard360.app.databinding.FragmentHomeBinding;
import com.roadguard360.app.models.LocalDataSummary;
import com.roadguard360.app.models.OfflinePackStatus;
import com.roadguard360.app.models.SafetyFeature;
import com.roadguard360.app.services.ConnectivityMonitor;
import com.roadguard360.app.services.GpsStatusMonitor;
import com.roadguard360.app.services.RidingSessionManager;
import com.roadguard360.app.activities.WelcomeActivity;
import com.roadguard360.app.ui.helmet.HelmetSafetyActivity;
import com.roadguard360.app.utils.GreetingPeriod;

import java.util.Calendar;

public final class HomeFragment extends Fragment {

    private FragmentHomeBinding binding;
    private ConnectivityMonitor connectivityMonitor;
    private GpsStatusMonitor gpsStatusMonitor;
    private OfflinePackRepository offlinePackRepository;
    private RidingSessionManager ridingSessionManager;
    private RidingSessionManager.OnChangeListener sessionListener;
    private SafetyFeatureAdapter featureAdapter;

    @Nullable
    private OfflinePackStatus offlinePackStatus;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RoadGuardApplication application =
                (RoadGuardApplication) requireContext().getApplicationContext();
        connectivityMonitor = application.connectivityMonitor();
        gpsStatusMonitor = application.gpsStatusMonitor();
        offlinePackRepository = application.offlinePackRepository();
        ridingSessionManager = application.ridingSessionManager();

        binding.appValue.setText(R.string.safety_app_ready);
        renderGreeting();
        setUpFeatureGrid();
        observeConnectivity();
        observeGpsAvailability();
        observeSavedData();
        loadOfflinePack();
        renderSafetySummary();

        sessionListener = () -> {
            if (featureAdapter != null && ridingSessionManager != null) {
                featureAdapter.setRidingUnlocked(ridingSessionManager.isRidingUnlocked());
            }
        };
        ridingSessionManager.addListener(sessionListener);
        binding.sosButton.setOnClickListener(button -> showSosDialog());
    }

    @Override
    public void onResume() {
        super.onResume();
        if (gpsStatusMonitor != null) {
            gpsStatusMonitor.refresh();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && gpsStatusMonitor != null) {
            gpsStatusMonitor.refresh();
        }
        if (!hidden && featureAdapter != null && ridingSessionManager != null) {
            featureAdapter.setRidingUnlocked(ridingSessionManager.isRidingUnlocked());
        }
    }

    private void renderGreeting() {
        GreetingPeriod period = GreetingPeriod.forHour(
                Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
        switch (period) {
            case MORNING:
                binding.greetingText.setText(R.string.greeting_morning);
                break;
            case AFTERNOON:
                binding.greetingText.setText(R.string.greeting_afternoon);
                break;
            case EVENING:
                binding.greetingText.setText(R.string.greeting_evening);
                break;
            default:
                binding.greetingText.setText(R.string.greeting_night);
                break;
        }
    }

    private void setUpFeatureGrid() {
        int columns = getResources().getInteger(R.integer.feature_grid_columns);
        GridLayoutManager layoutManager = new GridLayoutManager(requireContext(), columns);
        binding.featureGrid.setLayoutManager(layoutManager);
        binding.featureGrid.addItemDecoration(new FeatureGridSpacingDecoration(
                columns,
                getResources().getDimensionPixelSize(R.dimen.spacing_m)));
        boolean unlocked = ridingSessionManager != null && ridingSessionManager.isRidingUnlocked();
        featureAdapter = new SafetyFeatureAdapter(this::handleFeatureClick, unlocked);
        binding.featureGrid.setAdapter(featureAdapter);
        binding.featureGrid.setHasFixedSize(true);
        binding.featureGrid.setItemAnimator(null);
    }

    private void observeConnectivity() {
        connectivityMonitor.state().observe(
                getViewLifecycleOwner(), this::renderConnectivity);
    }

    private void renderConnectivity(ConnectivityMonitor.State state) {
        ConnectivityMonitor.State current =
                state == null ? ConnectivityMonitor.State.UNKNOWN : state;

        int statusRes;
        int dotRes;
        int textRes;
        int messageRes;
        switch (current) {
            case ONLINE:
                statusRes = R.string.connectivity_online;
                dotRes = R.color.safety_green;
                textRes = R.color.safety_green_dark;
                messageRes = 0;
                break;
            case LIMITED:
                statusRes = R.string.connectivity_no_internet;
                dotRes = R.color.warning_amber;
                textRes = R.color.warning_amber_dark;
                messageRes = R.string.connectivity_limited_message;
                break;
            case OFFLINE:
                statusRes = R.string.connectivity_offline;
                dotRes = R.color.ink_muted;
                textRes = R.color.ink_secondary;
                messageRes = R.string.connectivity_offline_message;
                break;
            default:
                statusRes = R.string.connectivity_checking;
                dotRes = R.color.ink_muted;
                textRes = R.color.ink_muted;
                messageRes = 0;
                break;
        }

        binding.connectivityText.setText(statusRes);
        binding.connectionValue.setText(statusRes);
        binding.connectionValue.setTextColor(color(textRes));
        binding.connectionIcon.setImageTintList(ColorStateList.valueOf(color(textRes)));
        ViewCompat.setBackgroundTintList(
                binding.connectivityDot, ColorStateList.valueOf(color(dotRes)));
        binding.connectivityPill.setContentDescription(getString(
                R.string.connectivity_content_description, getString(statusRes)));

        if (messageRes == 0) {
            binding.connectivityMessage.setVisibility(View.GONE);
        } else {
            binding.connectivityMessage.setVisibility(View.VISIBLE);
            binding.connectivityMessage.setText(messageRes);
        }
    }

    private void observeGpsAvailability() {
        gpsStatusMonitor.availability().observe(
                getViewLifecycleOwner(), this::renderGpsAvailability);
    }

    private void renderGpsAvailability(GpsStatusMonitor.Availability availability) {
        int labelRes;
        int toneRes;
        switch (availability) {
            case ENABLED:
                labelRes = R.string.gps_enabled;
                toneRes = R.color.safety_green_dark;
                break;
            case DISABLED:
                labelRes = R.string.gps_disabled;
                toneRes = R.color.warning_amber_dark;
                break;
            case UNSUPPORTED:
                labelRes = R.string.gps_unsupported;
                toneRes = R.color.emergency_red_dark;
                break;
            default:
                labelRes = R.string.gps_checking;
                toneRes = R.color.ink_muted;
                break;
        }
        binding.gpsValue.setText(labelRes);
        binding.gpsValue.setTextColor(color(toneRes));
        binding.gpsIcon.setImageTintList(ColorStateList.valueOf(color(toneRes)));
    }

    private void observeSavedData() {
        RoadGuardApplication application =
                (RoadGuardApplication) requireContext().getApplicationContext();
        application.localDataSummaryRepository().observeSummary()
                .observe(getViewLifecycleOwner(), this::renderSavedData);
    }

    private void renderSavedData(@Nullable LocalDataSummary summary) {
        if (binding == null) {
            return;
        }
        int reportCount = summary == null ? 0 : summary.pendingReports();
        if (reportCount <= 0) {
            binding.savedValue.setText(R.string.saved_data_none);
            binding.savedValue.setTextColor(color(R.color.ink_muted));
            binding.savedIcon.setImageTintList(ColorStateList.valueOf(color(R.color.ink_muted)));
            return;
        }
        binding.savedValue.setText(getResources().getQuantityString(
                R.plurals.saved_reports_count, reportCount, reportCount));
        binding.savedValue.setTextColor(color(R.color.safety_green_dark));
        binding.savedIcon.setImageTintList(ColorStateList.valueOf(color(R.color.safety_green_dark)));
    }

    private void loadOfflinePack() {
        offlinePackStatus = null;
        offlinePackRepository.loadStatus(status -> {
            if (binding == null) {
                return;
            }
            offlinePackStatus = status;
            renderOfflinePack(status);
            renderSafetySummary();
        });
    }

    private void renderOfflinePack(OfflinePackStatus status) {
        int toneRes;
        switch (status.state()) {
            case READY:
                binding.offlineValue.setText(getResources().getQuantityString(
                        R.plurals.offline_resources_ready,
                        status.contactCount(),
                        status.contactCount()));
                toneRes = R.color.safety_green_dark;
                break;
            case INCOMPLETE:
                binding.offlineValue.setText(R.string.offline_incomplete);
                toneRes = R.color.warning_amber_dark;
                break;
            default:
                binding.offlineValue.setText(R.string.offline_unavailable);
                toneRes = R.color.emergency_red_dark;
                break;
        }
        binding.offlineValue.setTextColor(color(toneRes));
        binding.offlineIcon.setImageTintList(ColorStateList.valueOf(color(toneRes)));
    }

    private void renderSafetySummary() {
        if (offlinePackStatus == null) {
            styleSummary(
                    R.string.safety_summary_checking,
                    R.color.warning_amber_soft,
                    R.color.warning_amber_dark);
            return;
        }

        if (offlinePackStatus.state() == OfflinePackStatus.State.READY) {
            styleSummary(
                    R.string.safety_summary_ready,
                    R.color.safety_green_soft,
                    R.color.safety_green_dark);
        } else {
            styleSummary(
                    R.string.safety_summary_problem,
                    R.color.emergency_red_soft,
                    R.color.emergency_red_dark);
        }
    }

    private void styleSummary(
            @StringRes int textRes,
            @ColorRes int backgroundRes,
            @ColorRes int foregroundRes) {
        binding.safetySummaryText.setText(textRes);
        binding.safetySummaryText.setTextColor(color(foregroundRes));
        ViewCompat.setBackgroundTintList(
                binding.safetySummary,
                ColorStateList.valueOf(color(backgroundRes)));
        ViewCompat.setBackgroundTintList(
                binding.safetySummaryDot,
                ColorStateList.valueOf(color(foregroundRes)));
    }

    private void handleFeatureClick(SafetyFeature feature) {
        if (feature.requiresRidingSession()
                && (ridingSessionManager == null || !ridingSessionManager.isRidingUnlocked())) {
            showRidingLockDialog();
            return;
        }

        if (feature == SafetyFeature.SPEED_ALERT) {
            startActivity(new android.content.Intent(requireContext(),
                    com.roadguard360.app.ui.speed.SpeedAlertActivity.class));
            return;
        }
        if (feature == SafetyFeature.ROAD_ALERTS) {
            startActivity(new android.content.Intent(requireContext(),
                    com.roadguard360.app.ui.alerts.RoadAlertsActivity.class));
            return;
        }
        if (feature == SafetyFeature.PEOPLE_ALERT) {
            startActivity(new android.content.Intent(requireContext(),
                    com.roadguard360.app.ui.people.PeopleAlertActivity.class));
            return;
        }
        if (feature == SafetyFeature.HELMET_SAFETY) {
            startActivity(new android.content.Intent(requireContext(),
                    com.roadguard360.app.ui.helmet.HelmetSafetyActivity.class));
            return;
        }
        if (feature == SafetyFeature.EMERGENCY_RELAY) {
            startActivity(new android.content.Intent(requireContext(),
                    com.roadguard360.app.ui.relay.EmergencyRelayActivity.class));
            return;
        }
        if (feature == SafetyFeature.MY_SAFETY) {
            View navigation = requireActivity().findViewById(R.id.bottom_navigation);
            if (navigation instanceof com.google.android.material.bottomnavigation.BottomNavigationView) {
                ((com.google.android.material.bottomnavigation.BottomNavigationView) navigation)
                        .setSelectedItemId(R.id.nav_profile);
            }
            return;
        }
        Snackbar snackbar = Snackbar.make(
                binding.getRoot(),
                getString(
                        R.string.feature_placeholder_message,
                        getString(feature.labelRes())),
                Snackbar.LENGTH_SHORT);
        View anchor = requireActivity().findViewById(R.id.bottom_navigation);
        if (anchor != null) {
            snackbar.setAnchorView(anchor);
        }
        snackbar.show();
    }

    private void showRidingLockDialog() {
        boolean explore = ridingSessionManager == null
                || !ridingSessionManager.hasChosenMode()
                || ridingSessionManager.mode() == com.roadguard360.app.models.AppMode.EXPLORE;
        int title = explore ? R.string.riding_locked_explore_title : R.string.riding_locked_title;
        int body = explore ? R.string.riding_locked_explore_message : R.string.riding_locked_rider_message;
        int action = explore ? R.string.riding_locked_switch_mode : R.string.riding_locked_verify;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(body)
                .setPositiveButton(action, (dialog, which) -> {
                    android.content.Intent intent = explore
                            ? new android.content.Intent(requireContext(), WelcomeActivity.class)
                            : new android.content.Intent(requireContext(), HelmetSafetyActivity.class);
                    if (explore) {
                        intent.putExtra(WelcomeActivity.EXTRA_FORCE_CHOICE, true);
                    }
                    startActivity(intent);
                })
                .setNegativeButton(R.string.riding_locked_cancel, null)
                .show();
    }

    private void showSosDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_sos, null);
        new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .setPositiveButton(R.string.sos_dialog_open_relay, (dialog, which) -> {
                    startActivity(new android.content.Intent(requireContext(),
                            com.roadguard360.app.ui.crash.CrashSosActivity.class));
                })
                .setNeutralButton(R.string.feature_emergency_relay, (dialog, which) -> {
                    startActivity(new android.content.Intent(requireContext(),
                            com.roadguard360.app.ui.relay.EmergencyRelayActivity.class));
                })
                .setNegativeButton(R.string.sos_dialog_dismiss, (dialog, which) -> dialog.dismiss())
                .show();
    }

    private int color(@ColorRes int colorRes) {
        return ContextCompat.getColor(requireContext(), colorRes);
    }

    @Override
    public void onDestroyView() {
        if (ridingSessionManager != null && sessionListener != null) {
            ridingSessionManager.removeListener(sessionListener);
        }
        featureAdapter = null;
        super.onDestroyView();
        binding = null;
    }
}

