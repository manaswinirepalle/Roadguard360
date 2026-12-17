package com.roadguard360.app.activities;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.databinding.ActivityMainBinding;
import com.roadguard360.app.services.RidingSessionManager;
import com.roadguard360.app.services.RidingSessionRules;
import com.roadguard360.app.ui.helmet.HelmetSafetyActivity;
import com.roadguard360.app.ui.home.HomeFragment;
import com.roadguard360.app.ui.map.MapFragment;
import com.roadguard360.app.ui.profile.ProfileFragment;
import com.roadguard360.app.ui.reports.ReportsFragment;

public final class MainActivity extends AppCompatActivity {

    private static final String STATE_DESTINATION = "active_destination";
    private static final String TAG_HOME = "destination_home";
    private static final String TAG_MAP = "destination_map";
    private static final String TAG_REPORTS = "destination_reports";
    private static final String TAG_PROFILE = "destination_profile";

    private ActivityMainBinding binding;
    private RidingSessionManager sessionManager;
    private RidingSessionManager.OnChangeListener sessionListener;
    private int activeDestination = R.id.nav_home;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureEdgeToEdge();

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = ((RoadGuardApplication) getApplication()).ridingSessionManager();
        if (!sessionManager.hasChosenMode()) {
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
            return;
        }

        sessionListener = this::updateSessionBar;
        sessionManager.addListener(sessionListener);
        updateSessionBar();
        applySystemBarInsets();
        restoreDestination(savedInstanceState);
        attachNavigationListener();
        registerBackNavigation();
    }

    @SuppressWarnings("deprecation")
    private void configureEdgeToEdge() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                getWindow().setNavigationBarContrastEnforced(false);
            }
            controller.setAppearanceLightNavigationBars(true);
        } else {
            // API 24-25 has no dark navigation icons, so keep the bar opaque navy.
            getWindow().setNavigationBarColor(
                    ContextCompat.getColor(this, R.color.deep_navy));
        }
    }

    private void applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            Insets systemBars =
                    windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            ViewGroup.LayoutParams statusBarParams =
                    binding.statusBarFill.getLayoutParams();
            if (statusBarParams.height != systemBars.top) {
                statusBarParams.height = systemBars.top;
                binding.statusBarFill.setLayoutParams(statusBarParams);
            }
            binding.bottomNavigation.setPadding(0, 0, 0, systemBars.bottom);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());
    }

    private void restoreDestination(Bundle savedInstanceState) {
        if (savedInstanceState != null) {
            activeDestination = savedInstanceState.getInt(
                    STATE_DESTINATION, R.id.nav_home);
            binding.bottomNavigation.getMenu()
                    .findItem(activeDestination)
                    .setChecked(true);
        } else {
            activeDestination = R.id.nav_home;
        }
        showDestination(activeDestination);
    }

    private void attachNavigationListener() {
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            int destination = item.getItemId();
            if (destination != activeDestination) {
                showDestination(destination);
            }
            return true;
        });
    }

    private void showDestination(int destination) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        String targetTag = tagFor(destination);
        String currentTag = tagFor(activeDestination);

        Fragment target = fragmentManager.findFragmentByTag(targetTag);
        Fragment current = fragmentManager.findFragmentByTag(currentTag);
        if (target != null && target == current) {
            activeDestination = destination;
            return;
        }

        FragmentTransaction transaction = fragmentManager.beginTransaction();
        if (current != null) {
            transaction.hide(current);
        }
        if (target == null) {
            transaction.add(R.id.destination_container, createFragment(destination), targetTag);
        } else {
            transaction.show(target);
        }
        transaction.commitNow();
        activeDestination = destination;
    }

    private void registerBackNavigation() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (activeDestination != R.id.nav_home) {
                    binding.bottomNavigation.setSelectedItemId(R.id.nav_home);
                    return;
                }
                setEnabled(false);
                getOnBackPressedDispatcher().onBackPressed();
            }
        });
    }

    private Fragment createFragment(int destination) {
        if (destination == R.id.nav_map) {
            return new MapFragment();
        }
        if (destination == R.id.nav_reports) {
            return new ReportsFragment();
        }
        if (destination == R.id.nav_profile) {
            return new ProfileFragment();
        }
        return new HomeFragment();
    }

    private String tagFor(int destination) {
        if (destination == R.id.nav_map) {
            return TAG_MAP;
        }
        if (destination == R.id.nav_reports) {
            return TAG_REPORTS;
        }
        if (destination == R.id.nav_profile) {
            return TAG_PROFILE;
        }
        return TAG_HOME;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionManager != null) {
            updateSessionBar();
        }
    }

    private void updateSessionBar() {
        if (binding == null || sessionManager == null) {
            return;
        }
        RidingSessionRules.RequiredAction action =
                RidingSessionRules.requiredAction(sessionManager.mode(), sessionManager.isSessionActive());
        int dotColor;
        int text;
        int buttonText;

        switch (action) {
            case END_SESSION:
                dotColor = R.color.safety_green_dark;
                text = R.string.session_bar_active;
                buttonText = R.string.session_action_end;
                break;
            case VERIFY_HELMET:
                dotColor = R.color.warning_amber_dark;
                text = R.string.session_bar_locked;
                buttonText = R.string.session_action_verify;
                break;
            case SWITCH_MODE:
            default:
                dotColor = R.color.ink_muted;
                text = R.string.session_bar_explore;
                buttonText = R.string.session_action_switch_mode;
                break;
        }

        binding.sessionBarText.setText(text);
        binding.sessionBarAction.setText(buttonText);
        ViewCompat.setBackgroundTintList(
                binding.sessionBarDot,
                ColorStateList.valueOf(ContextCompat.getColor(this, dotColor)));
        ViewCompat.setBackgroundTintList(
                binding.sessionBar,
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.surface_card)));
        binding.sessionBarAction.setOnClickListener(v -> handleSessionAction(action));
    }

    private void handleSessionAction(RidingSessionRules.RequiredAction action) {
        if (action == RidingSessionRules.RequiredAction.END_SESSION) {
            sessionManager.endSession();
            Toast.makeText(this, R.string.session_ended_toast, Toast.LENGTH_SHORT).show();
            return;
        }
        if (action == RidingSessionRules.RequiredAction.VERIFY_HELMET) {
            startActivity(new Intent(this, HelmetSafetyActivity.class));
            return;
        }
        Intent intent = new Intent(this, WelcomeActivity.class);
        intent.putExtra(WelcomeActivity.EXTRA_FORCE_CHOICE, true);
        startActivity(intent);
    }

    @Override
    protected void onDestroy() {
        if (sessionManager != null && sessionListener != null) {
            sessionManager.removeListener(sessionListener);
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt(STATE_DESTINATION, activeDestination);
        super.onSaveInstanceState(outState);
    }
}
