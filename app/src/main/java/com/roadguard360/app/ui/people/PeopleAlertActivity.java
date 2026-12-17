package com.roadguard360.app.ui.people;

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

import com.google.common.util.concurrent.ListenableFuture;
import com.roadguard360.app.R;
import com.roadguard360.app.databinding.ActivityPeopleAlertBinding;
import com.roadguard360.app.services.CameraPermissionController;
import com.roadguard360.app.services.PersonDetectionProcessor;
import com.roadguard360.app.services.PersonDetectorHelper;
import com.roadguard360.app.services.RidingSessionGate;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class PeopleAlertActivity extends AppCompatActivity implements PersonDetectorHelper.Listener {

    private static final String TAG = "PeopleAlertActivity";
    private static final String PREFS = "people_alert_preferences";
    private static final String KEY_VOICE = "voice_enabled";
    private static final long VOICE_COOLDOWN_MS = 5000L;

    private ActivityPeopleAlertBinding binding;
    private PersonDetectorHelper detectorHelper;
    private CameraPermissionController permissionController;
    private ExecutorService analysisExecutor;
    private ProcessCameraProvider cameraProvider;
    private TextToSpeech textToSpeech;
    private boolean ttsReady;
    private boolean voiceEnabled = true;
    private boolean scanning;
    private boolean usingFrontCamera;
    private boolean awaitingRidingGate;
    private long lastSpokenMs;
    private final AtomicBoolean processing = new AtomicBoolean(false);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!RidingSessionGate.ensureUnlocked(this)) {
            awaitingRidingGate = true;
            return;
        }
        binding = ActivityPeopleAlertBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.peopleToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.peopleToolbar.setNavigationOnClickListener(v -> finish());

        permissionController = new CameraPermissionController(
                this,
                this::startScanning,
                this::showPermissionDenied,
                R.string.people_permission_rationale,
                R.string.people_permission_denied_settings,
                R.string.people_permission_needed_toast);

        voiceEnabled = getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(KEY_VOICE, true);
        binding.voiceSwitch.setChecked(voiceEnabled);
        binding.voiceSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            voiceEnabled = isChecked;
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(KEY_VOICE, isChecked).apply();
        });

        binding.startStopButton.setOnClickListener(v -> {
            if (scanning) {
                stopScanning(true);
            } else {
                permissionController.request();
            }
        });

        analysisExecutor = Executors.newSingleThreadExecutor();
        detectorHelper = new PersonDetectorHelper(this, PersonDetectionProcessor.DEFAULT_THRESHOLD, this);
        initTextToSpeech();
        updateStatus(getString(R.string.people_status_ready), getString(R.string.people_status_ready_body), false);
        updateModelStatus(getString(R.string.people_model_checking));
        // Load model in background; do not block UI.
        analysisExecutor.execute(() -> {
            try {
                detectorHelper.setup();
                runOnUiThread(() -> updateModelStatus(getString(R.string.people_model_ready)));
            } catch (Exception e) {
                Log.e(TAG, "Model setup failed", e);
                runOnUiThread(() -> {
                    updateModelStatus(getString(R.string.people_model_error, safeMessage(e)));
                    binding.startStopButton.setEnabled(false);
                    updateStatus(getString(R.string.people_status_error), getString(R.string.people_model_error, safeMessage(e)), false);
                });
            }
        });
    }

    private void startScanning() {
        if (scanning) return;
        if (!CameraPermissionController.hasCameraFeature(this)) {
            showCameraUnavailable();
            return;
        }
        if (!detectorHelper.isReady()) {
            Toast.makeText(this, R.string.people_model_not_ready, Toast.LENGTH_SHORT).show();
            return;
        }
        binding.startStopButton.setEnabled(false);
        updateStatus(getString(R.string.people_status_starting), getString(R.string.people_status_starting_body), false);
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindCameraUseCases();
                scanning = true;
                binding.startStopButton.setText(R.string.people_stop);
                binding.startStopButton.setEnabled(true);
                binding.cameraPlaceholder.setVisibility(View.GONE);
                binding.detectionOverlay.setVisibility(View.VISIBLE);
                updateStatus(getString(R.string.people_status_scanning), getString(R.string.people_status_scanning_body), false);
            } catch (Exception e) {
                Log.e(TAG, "Camera start failed", e);
                scanning = false;
                if (cameraProvider != null) cameraProvider.unbindAll();
                binding.startStopButton.setText(R.string.people_start);
                binding.startStopButton.setEnabled(true);
                showCameraError(e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindCameraUseCases() {
        if (cameraProvider == null) return;
        cameraProvider.unbindAll();
        Preview preview = new Preview.Builder().build();
        preview.setSurfaceProvider(binding.cameraPreview.getSurfaceProvider());

        ImageAnalysis analysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build();
        analysis.setAnalyzer(analysisExecutor, this::analyzeImage);

        CameraSelector selector = CameraSelector.DEFAULT_BACK_CAMERA;
        try {
            cameraProvider.bindToLifecycle(this, selector, preview, analysis);
            usingFrontCamera = false;
        } catch (Exception e) {
            // Try front camera if back camera unavailable.
            try {
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis);
                usingFrontCamera = true;
                Toast.makeText(this, R.string.people_using_front_camera, Toast.LENGTH_SHORT).show();
            } catch (Exception e2) {
                throw e2;
            }
        }
    }

    private void analyzeImage(@NonNull ImageProxy imageProxy) {
        if (!scanning || detectorHelper == null || !detectorHelper.isReady()) {
            imageProxy.close();
            return;
        }
        if (!processing.compareAndSet(false, true)) {
            imageProxy.close(); // drop frame if busy
            return;
        }
        try {
            // Copy bitmap because we close the imageProxy before async UI work completes.
            android.graphics.Bitmap bitmap = imageProxy.toBitmap();
            int rotation = imageProxy.getImageInfo().getRotationDegrees();
            detectorHelper.detect(bitmap, rotation);
        } catch (Exception e) {
            Log.e(TAG, "Frame analysis failed", e);
        } finally {
            processing.set(false);
            try {
                imageProxy.close();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onResults(@NonNull PersonDetectorHelper.Result result) {
        if (!scanning) return;
        runOnUiThread(() -> {
            if (!scanning) return;
            int count = result.detections.size();
            binding.detectionOverlay.setDetections(
                    result.detections, result.inputWidth, result.inputHeight, usingFrontCamera);
            if (count > 0) {
                float best = 0f;
                int centerViewCount = 0;
                for (PersonDetectionProcessor.Detection d : result.detections) {
                    if (d.score > best) best = d.score;
                    if (PersonDetectionProcessor.isInCenterAttentionZone(
                            d, result.inputWidth, result.inputHeight)) centerViewCount++;
                }
                String confidence = Math.round(best * 100) + "%";
                String body = getString(R.string.people_detection_summary,
                        count, centerViewCount, confidence);
                updateStatus(getString(R.string.people_status_detected), body, true);
                maybeSpeak();
            } else {
                updateStatus(getString(R.string.people_status_scanning), getString(R.string.people_status_scanning_body), false);
            }
        });
    }

    @Override
    public void onError(@NonNull String message) {
        runOnUiThread(() -> {
            if (!scanning) return;
            binding.detectionOverlay.clearDetections();
            updateStatus(getString(R.string.people_status_error),
                    getString(R.string.people_detection_issue_detail, message), false);
        });
    }

    private void maybeSpeak() {
        long now = System.currentTimeMillis();
        if (!PersonDetectionProcessor.shouldSpeak(true, voiceEnabled, ttsReady, now, lastSpokenMs, VOICE_COOLDOWN_MS)) {
            return;
        }
        if (textToSpeech == null) return;
        int result = textToSpeech.speak(getString(R.string.people_tts_detected), TextToSpeech.QUEUE_FLUSH, null, "people_detected");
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
        binding.detectionOverlay.setVisibility(View.GONE);
        binding.detectionOverlay.clearDetections();
        if (textToSpeech != null) {
            textToSpeech.stop();
        }
        binding.startStopButton.setText(R.string.people_start);
        binding.startStopButton.setEnabled(detectorHelper != null && detectorHelper.isReady());
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        lastSpokenMs = 0L;
        if (userInitiated) {
            updateStatus(getString(R.string.people_status_ready), getString(R.string.people_status_stopped_body), false);
        }
    }

    private void showPermissionDenied() {
        updateStatus(getString(R.string.people_status_permission), getString(R.string.people_permission_rationale), false);
    }

    private void showCameraUnavailable() {
        binding.startStopButton.setEnabled(false);
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        updateStatus(getString(R.string.people_status_camera_unavailable), getString(R.string.people_camera_unavailable_body), false);
    }

    private void showCameraError(Exception e) {
        binding.cameraPlaceholder.setVisibility(View.VISIBLE);
        updateStatus(getString(R.string.people_status_camera_unavailable), getString(R.string.people_camera_error_body, safeMessage(e)), false);
    }

    private void updateModelStatus(String text) {
        binding.modelStatusValue.setText(text);
    }

    private void updateStatus(String title, String body, boolean detected) {
        binding.statusTitle.setText(title);
        binding.statusBody.setText(body);
        binding.statusCard.setStrokeColor(ContextCompat.getColor(this, detected ? R.color.emergency_red : R.color.line));
        binding.statusCard.setCardBackgroundColor(ContextCompat.getColor(this, detected ? R.color.emergency_red_soft : R.color.surface_card));
        binding.statusTitle.setTextColor(ContextCompat.getColor(this, detected ? R.color.emergency_red_dark : R.color.ink));
        binding.statusBody.setTextColor(ContextCompat.getColor(this, detected ? R.color.emergency_red_dark : R.color.ink_secondary));
        binding.detectionBadge.setVisibility(detected ? View.VISIBLE : View.GONE);
    }

    private void initTextToSpeech() {
        textToSpeech = new TextToSpeech(getApplicationContext(), status -> {
            if (status != TextToSpeech.SUCCESS) {
                ttsReady = false;
                return;
            }
            int lang = textToSpeech.setLanguage(Locale.getDefault());
            ttsReady = lang != TextToSpeech.LANG_MISSING_DATA && lang != TextToSpeech.LANG_NOT_SUPPORTED;
        });
    }

    private String safeMessage(Exception e) {
        String msg = e.getMessage();
        if (msg == null || msg.trim().isEmpty()) return e.getClass().getSimpleName();
        return e.getClass().getSimpleName() + ": " + msg.trim();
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
        if (scanning) {
            stopScanning(false);
            updateStatus(getString(R.string.people_status_ready), getString(R.string.people_status_stopped_left_screen), false);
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