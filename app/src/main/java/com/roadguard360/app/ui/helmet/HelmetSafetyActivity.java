package com.roadguard360.app.ui.helmet;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.content.ContextCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.common.util.concurrent.ListenableFuture;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.activities.MainActivity;
import com.roadguard360.app.activities.WelcomeActivity;
import com.roadguard360.app.databinding.ActivityHelmetSafetyBinding;
import com.roadguard360.app.services.CameraPermissionController;
import com.roadguard360.app.services.HelmetDetection;
import com.roadguard360.app.services.HelmetModelDetectorHelper;
import com.roadguard360.app.services.RidingSessionManager;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The single helmet verification screen. It opens the real front camera, runs the
 * bundled on-device detector, and never starts a ride without an explicit user
 * confirmation of a real detection result.
 */
public final class HelmetSafetyActivity extends AppCompatActivity
        implements HelmetModelDetectorHelper.Listener {

    private static final String TAG = "HelmetSafetyActivity";
    private static final String PREFS = "helmet_safety_preferences";
    private static final String KEY_VOICE = "voice_enabled";
    private static final long VOICE_COOLDOWN_MS = 7000L;

    private ActivityHelmetSafetyBinding binding;
    private RidingSessionManager sessionManager;
    private HelmetModelDetectorHelper detectorHelper;
    private HelmetDetection helmetDetection;
    private CameraPermissionController permissionController;
    private ExecutorService analysisExecutor;
    private ProcessCameraProvider cameraProvider;
    private TextToSpeech textToSpeech;

    private boolean ttsReady;
    private boolean voiceEnabled = true;
    private boolean scanning;
    private boolean modelSupportsHelmetClasses;
    private boolean showingVerifiedState;
    private boolean confirmationCandidate;
    private float bestHelmetScore;
    private int stableHelmetFrames;
    private long lastSpokenMs;
    private final AtomicBoolean processing = new AtomicBoolean(false);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHelmetSafetyBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.helmetToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.helmetToolbar.setNavigationOnClickListener(v -> finish());

        sessionManager = ((RoadGuardApplication) getApplication()).ridingSessionManager();
        if (sessionManager.isRidingUnlocked()) {
            renderAlreadyVerified();
            return;
        }
        if (!sessionManager.hasChosenMode() || sessionManager.mode()
                == com.roadguard360.app.models.AppMode.EXPLORE) {
            showModeSwitchDialog();
            return;
        }
        setupVerificationUi(savedInstanceState);
    }

    private void renderAlreadyVerified() {
        showingVerifiedState = true;
        binding.modelStatusValue.setText(R.string.helmet_session_one_check);
        updateStatus(HelmetDetection.Status.HELMET_DETECTED,
                getString(R.string.helmet_session_active_title),
                getString(R.string.helmet_session_active_body));
        binding.startStopButton.setText(R.string.helmet_return_to_app);
        binding.startStopButton.setEnabled(true);
        binding.startStopButton.setOnClickListener(v -> returnToMain());
        binding.confirmButton.setVisibility(View.GONE);
        binding.voiceSwitch.setVisibility(View.GONE);
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
    }

    private void showModeSwitchDialog() {
        showingVerifiedState = false;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.riding_locked_explore_title)
                .setMessage(R.string.helmet_switch_to_rider)
                .setPositiveButton(R.string.riding_locked_switch_mode, (dialog, which) -> {
                    Intent intent = new Intent(this, WelcomeActivity.class);
                    intent.putExtra(WelcomeActivity.EXTRA_FORCE_CHOICE, true);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton(R.string.riding_locked_cancel, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .show();
    }

    private void setupVerificationUi(@Nullable Bundle savedInstanceState) {
        showingVerifiedState = false;
        permissionController = new CameraPermissionController(
                this,
                this::startScanning,
                this::showPermissionDenied,
                R.string.helmet_permission_rationale,
                R.string.helmet_permission_denied_settings,
                R.string.helmet_permission_needed_toast);

        voiceEnabled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_VOICE, true);
        binding.voiceSwitch.setChecked(voiceEnabled);
        binding.voiceSwitch.setOnCheckedChangeListener((button, checked) -> {
            voiceEnabled = checked;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_VOICE, checked).apply();
        });

        binding.startStopButton.setEnabled(false);
        binding.startStopButton.setText(R.string.helmet_start_verification);
        binding.startStopButton.setOnClickListener(v -> {
            if (scanning) {
                stopScanning(true);
            } else {
                permissionController.request();
            }
        });
        binding.confirmButton.setEnabled(false);
        binding.confirmButton.setOnClickListener(v -> confirmAndStartRide());

        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 3;
        config.minConfidence = 0.55f;
        helmetDetection = new HelmetDetection(config);

        analysisExecutor = Executors.newSingleThreadExecutor();
        detectorHelper = new HelmetModelDetectorHelper(
                this,
                HelmetModelDetectorHelper.DEFAULT_MODEL_ASSET,
                HelmetModelDetectorHelper.DEFAULT_LABEL_ASSET,
                0.45f,
                this);
        initTextToSpeech();
        updateStatus(HelmetDetection.Status.SCANNING,
                getString(R.string.helmet_verification_ready_title),
                getString(R.string.helmet_verification_ready_body));
        binding.modelStatusValue.setText(R.string.helmet_model_checking);

        analysisExecutor.execute(() -> {
            try {
                detectorHelper.setup();
                boolean supported = detectorHelper.supportsHelmetClasses();
                modelSupportsHelmetClasses = supported;
                runOnUiThread(() -> {
                    if (!isUiAlive()) {
                        return;
                    }
                    if (supported) {
                        binding.modelStatusValue.setText(R.string.helmet_model_ready_bundled);
                        updateStatus(HelmetDetection.Status.SCANNING,
                                getString(R.string.helmet_verification_ready_title),
                                getString(R.string.helmet_verification_ready_body));
                        binding.startStopButton.setEnabled(true);
                    } else {
                        showModelUnavailable();
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Model setup failed", e);
                modelSupportsHelmetClasses = false;
                runOnUiThread(() -> {
                    if (isUiAlive()) {
                        showModelUnavailable();
                    }
                });
            }
        });
    }

    private void showModelUnavailable() {
        binding.modelStatusValue.setText(R.string.helmet_model_missing);
        updateStatus(HelmetDetection.Status.MODEL_UNAVAILABLE,
                getString(R.string.helmet_status_model_unavailable),
                getString(R.string.helmet_model_missing_body));
        binding.startStopButton.setEnabled(false);
        binding.confirmButton.setEnabled(false);
    }

    private void startScanning() {
        if (scanning) {
            return;
        }
        if (!hasFrontCamera()) {
            showCameraUnavailable();
            return;
        }
        if (detectorHelper == null || !detectorHelper.isReady() || !modelSupportsHelmetClasses) {
            showModelUnavailable();
            Toast.makeText(this, R.string.helmet_model_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }

        binding.startStopButton.setEnabled(false);
        updateStatus(HelmetDetection.Status.SCANNING,
                getString(R.string.helmet_status_starting),
                getString(R.string.helmet_status_starting_body));
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindFrontCamera();
                scanning = true;
                binding.startStopButton.setText(R.string.helmet_stop);
                binding.startStopButton.setEnabled(true);
                binding.cameraPlaceholder.setVisibility(View.GONE);
                updateStatus(HelmetDetection.Status.SCANNING,
                        getString(R.string.helmet_status_scanning),
                        getString(R.string.helmet_status_scanning_front));
            } catch (Exception e) {
                Log.e(TAG, "Camera start failed", e);
                scanning = false;
                if (cameraProvider != null) {
                    cameraProvider.unbindAll();
                }
                binding.startStopButton.setText(R.string.helmet_start_verification);
                binding.startStopButton.setEnabled(true);
                showCameraError(e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private boolean hasFrontCamera() {
        return getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT);
    }

    private void bindFrontCamera() {
        if (cameraProvider == null) {
            return;
        }
        cameraProvider.unbindAll();
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(binding.cameraPreview.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build();
        analysis.setAnalyzer(analysisExecutor, this::analyzeImage);

        // Verification is explicitly front-camera-only. No silent back-camera fallback.
        cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis);
    }

    private void analyzeImage(@NonNull ImageProxy imageProxy) {
        if (!scanning || detectorHelper == null || !detectorHelper.isReady()) {
            imageProxy.close();
            return;
        }
        if (!processing.compareAndSet(false, true)) {
            imageProxy.close();
            return;
        }
        android.graphics.Bitmap bitmap = null;
        try {
            bitmap = imageProxy.toBitmap();
            detectorHelper.detect(bitmap, imageProxy.getImageInfo().getRotationDegrees());
        } catch (Exception e) {
            Log.e(TAG, "Frame analysis failed", e);
        } finally {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            processing.set(false);
            try {
                imageProxy.close();
            } catch (Exception ignored) {
                // CameraX may already have closed the image during teardown.
            }
        }
    }

    @Override
    public void onResults(@NonNull HelmetModelDetectorHelper.Result result) {
        if (!scanning) {
            return;
        }
        runOnUiThread(() -> {
            if (!scanning || !isUiAlive()) {
                return;
            }
            HelmetDetection.Assessment assessment =
                    helmetDetection.assess(result.detections, modelSupportsHelmetClasses);
            bestHelmetScore = bestHelmetScore(result.detections);
            if (assessment.status == HelmetDetection.Status.HELMET_DETECTED
                    && bestHelmetScore >= 0.55f) {
                stableHelmetFrames++;
            } else {
                stableHelmetFrames = 0;
            }
            confirmationCandidate = assessment.status == HelmetDetection.Status.HELMET_DETECTED
                    && stableHelmetFrames >= 3
                    && bestHelmetScore >= 0.55f;
            applyAssessment(assessment);
            binding.confirmButton.setEnabled(confirmationCandidate);
        });
    }

    @Override
    public void onError(@NonNull String message) {
        runOnUiThread(() -> {
            if (!scanning || !isUiAlive()) {
                return;
            }
            confirmationCandidate = false;
            stableHelmetFrames = 0;
            binding.confirmButton.setEnabled(false);
            updateStatus(HelmetDetection.Status.UNABLE_TO_DETERMINE,
                    getString(R.string.helmet_detection_issue),
                    getString(R.string.helmet_detection_issue_detail, message));
        });
    }

    private void applyAssessment(@NonNull HelmetDetection.Assessment assessment) {
        String title;
        switch (assessment.status) {
            case HELMET_DETECTED:
                title = getString(R.string.helmet_status_detected);
                break;
            case POSSIBLE_VIOLATION:
                title = getString(R.string.helmet_status_possible_violation);
                maybeSpeak();
                break;
            case UNABLE_TO_DETERMINE:
                title = getString(R.string.helmet_status_unable);
                break;
            case MODEL_UNAVAILABLE:
                title = getString(R.string.helmet_status_model_unavailable);
                break;
            case CAMERA_UNAVAILABLE:
                title = getString(R.string.helmet_status_camera_unavailable);
                break;
            case SCANNING:
            default:
                title = getString(R.string.helmet_status_scanning);
                break;
        }

        StringBuilder body = new StringBuilder(assessment.message);
        if (assessment.status == HelmetDetection.Status.HELMET_DETECTED
                && bestHelmetScore > 0f) {
            body.append(' ').append(getString(R.string.helmet_detection_confidence,
                    Math.round(bestHelmetScore * 100f)));
        }
        if (assessment.status == HelmetDetection.Status.UNABLE_TO_DETERMINE
                || assessment.status == HelmetDetection.Status.SCANNING) {
            body.append(' ').append(getString(R.string.helmet_lighting_hint));
        }
        updateStatus(assessment.status, title, body.toString());
    }

    private static float bestHelmetScore(@NonNull List<HelmetDetection.Detection> detections) {
        float best = 0f;
        for (HelmetDetection.Detection detection : detections) {
            if (detection != null && HelmetDetection.isHelmet(detection.label)
                    && detection.score > best) {
                best = detection.score;
            }
        }
        return best;
    }

    private void confirmAndStartRide() {
        if (!confirmationCandidate) {
            return;
        }
        stableHelmetFrames = 0;
        sessionManager.startSession(getString(
                R.string.helmet_session_note, Math.round(bestHelmetScore * 100f)));
        scanning = false;
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (textToSpeech != null) {
            textToSpeech.stop();
        }
        Toast.makeText(this, R.string.helmet_session_started_note, Toast.LENGTH_LONG).show();
        returnToMain();
    }

    private void returnToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    private void maybeSpeak() {
        long now = System.currentTimeMillis();
        if (!voiceEnabled || !ttsReady || textToSpeech == null) {
            return;
        }
        if (now - lastSpokenMs < VOICE_COOLDOWN_MS) {
            return;
        }
        int result = textToSpeech.speak(getString(R.string.helmet_tts_possible_issue),
                TextToSpeech.QUEUE_FLUSH, null, "helmet_warning");
        if (result == TextToSpeech.SUCCESS) {
            lastSpokenMs = now;
        }
    }

    private void stopScanning(boolean userInitiated) {
        scanning = false;
        processing.set(false);
        if (cameraProvider != null) {
            cameraProvider.unbindAll();
        }
        if (textToSpeech != null) {
            textToSpeech.stop();
        }
        binding.startStopButton.setText(R.string.helmet_start_verification);
        binding.startStopButton.setEnabled(detectorHelper != null
                && detectorHelper.isReady() && modelSupportsHelmetClasses);
        binding.confirmButton.setEnabled(false);
        confirmationCandidate = false;
        stableHelmetFrames = 0;
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        lastSpokenMs = 0L;
        if (userInitiated && isUiAlive()) {
            updateStatus(HelmetDetection.Status.SCANNING,
                    getString(R.string.helmet_verification_ready_title),
                    getString(R.string.helmet_verification_ready_body));
        }
    }

    private void showPermissionDenied() {
        if (!isUiAlive()) {
            return;
        }
        confirmationCandidate = false;
        binding.confirmButton.setEnabled(false);
        updateStatus(HelmetDetection.Status.CAMERA_UNAVAILABLE,
                getString(R.string.helmet_status_permission),
                getString(R.string.helmet_permission_rationale));
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
    }

    private void showCameraUnavailable() {
        if (!isUiAlive()) {
            return;
        }
        binding.startStopButton.setEnabled(false);
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        updateStatus(HelmetDetection.Status.CAMERA_UNAVAILABLE,
                getString(R.string.helmet_status_camera_unavailable),
                getString(R.string.helmet_camera_unavailable_body));
    }

    private void showCameraError(Exception e) {
        if (!isUiAlive()) {
            return;
        }
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        updateStatus(HelmetDetection.Status.CAMERA_UNAVAILABLE,
                getString(R.string.helmet_status_camera_unavailable),
                getString(R.string.helmet_camera_error_body, e.getClass().getSimpleName()));
    }

    private void updateStatus(@NonNull HelmetDetection.Status status,
                              @NonNull String title,
                              @NonNull String body) {
        binding.statusTitle.setText(title);
        binding.statusBody.setText(body);
        boolean warning = status == HelmetDetection.Status.POSSIBLE_VIOLATION;
        boolean ok = status == HelmetDetection.Status.HELMET_DETECTED;
        int stroke = warning ? R.color.emergency_red
                : (ok ? R.color.safety_green_dark : R.color.line);
        int background = warning ? R.color.emergency_red_soft
                : (ok ? R.color.safety_green_soft : R.color.surface_card);
        int foreground = warning ? R.color.emergency_red_dark
                : (ok ? R.color.safety_green_dark : R.color.ink);
        int bodyForeground = warning ? R.color.emergency_red_dark
                : (ok ? R.color.safety_green_dark : R.color.ink_secondary);
        binding.statusCard.setStrokeColor(ContextCompat.getColor(this, stroke));
        binding.statusCard.setCardBackgroundColor(ContextCompat.getColor(this, background));
        binding.statusTitle.setTextColor(ContextCompat.getColor(this, foreground));
        binding.statusBody.setTextColor(ContextCompat.getColor(this, bodyForeground));
        binding.detectionBadge.setVisibility(warning ? View.VISIBLE : View.GONE);
    }

    private void initTextToSpeech() {
        textToSpeech = new TextToSpeech(getApplicationContext(), status -> {
            if (status != TextToSpeech.SUCCESS) {
                ttsReady = false;
                return;
            }
            int language = textToSpeech.setLanguage(Locale.getDefault());
            ttsReady = language != TextToSpeech.LANG_MISSING_DATA
                    && language != TextToSpeech.LANG_NOT_SUPPORTED;
        });
    }

    private boolean isUiAlive() {
        return binding != null && !isFinishing() && !isDestroyed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (sessionManager != null && !isFinishing()
                && showingVerifiedState != sessionManager.isRidingUnlocked()) {
            recreate();
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (scanning) {
            stopScanning(false);
            if (isUiAlive()) {
                updateStatus(HelmetDetection.Status.SCANNING,
                        getString(R.string.helmet_verification_ready_title),
                        getString(R.string.helmet_verification_paused_body));
            }
        }
    }

    @Override
    protected void onDestroy() {
        stopScanning(false);
        if (detectorHelper != null) {
            detectorHelper.clear();
        }
        if (analysisExecutor != null) {
            analysisExecutor.shutdownNow();
        }
        if (textToSpeech != null) {
            textToSpeech.stop();
            textToSpeech.shutdown();
            textToSpeech = null;
        }
        super.onDestroy();
    }
}
