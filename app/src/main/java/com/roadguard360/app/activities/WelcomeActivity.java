package com.roadguard360.app.activities;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.databinding.ActivityWelcomeBinding;
import com.roadguard360.app.services.RidingSessionManager;
import com.roadguard360.app.services.RidingSessionRules;
import com.roadguard360.app.ui.helmet.HelmetSafetyActivity;

/** First-launch mode choice. Returning users go straight to the app shell. */
public final class WelcomeActivity extends AppCompatActivity {

    public static final String EXTRA_FORCE_CHOICE = "force_choice";

    private ActivityWelcomeBinding binding;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWelcomeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        RidingSessionManager sessionManager =
                ((RoadGuardApplication) getApplication()).ridingSessionManager();
        boolean forceChoice = getIntent().getBooleanExtra(EXTRA_FORCE_CHOICE, false);
        if (forceChoice || RidingSessionRules.shouldShowFirstWelcome(sessionManager.hasChosenMode())) {
            bindChoices(sessionManager);
        } else {
            startActivity(new Intent(this, MainActivity.class));
            finish();
        }
    }

    private void bindChoices(RidingSessionManager sessionManager) {
        binding.riderButton.setOnClickListener(v -> {
            sessionManager.chooseRider();
            startActivity(new Intent(this, HelmetSafetyActivity.class));
            finish();
        });
        binding.exploreButton.setOnClickListener(v -> {
            sessionManager.chooseExplore();
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
