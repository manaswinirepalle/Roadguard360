package com.roadguard360.app.services;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure detection result/filtering logic for Module 05.
 * Keeps threshold/cooldown decisions unit-testable without CameraX or TFLite.
 */
public final class PersonDetectionProcessor {

    public static final float DEFAULT_THRESHOLD = 0.55f;
    public static final long DEFAULT_VOICE_COOLDOWN_MS = 5000L;

    private PersonDetectionProcessor() {
    }

    public static List<Detection> filterPeople(@Nullable List<Detection> detections,
                                               float threshold) {
        if (detections == null || detections.isEmpty()) {
            return Collections.emptyList();
        }
        float safeThreshold = clampThreshold(threshold);
        List<Detection> filtered = new ArrayList<>();
        for (Detection detection : detections) {
            if (detection == null) continue;
            if (!"person".equalsIgnoreCase(detection.label)) continue;
            if (detection.score < safeThreshold) continue;
            filtered.add(detection);
        }
        return filtered;
    }

    public static float clampThreshold(float threshold) {
        if (Float.isNaN(threshold) || Float.isInfinite(threshold)) return DEFAULT_THRESHOLD;
        if (threshold < 0.1f) return 0.1f;
        if (threshold > 0.95f) return 0.95f;
        return threshold;
    }

    public static boolean isInCenterAttentionZone(@Nullable Detection detection,
                                                   int imageWidth,
                                                   int imageHeight) {
        if (detection == null || imageWidth <= 0 || imageHeight <= 0) return false;
        float centerX = (detection.left + detection.right) / (2f * imageWidth);
        float centerY = (detection.top + detection.bottom) / (2f * imageHeight);
        return centerX >= 0.35f && centerX <= 0.65f
                && centerY >= 0f && centerY <= 1f;
    }

    public static boolean shouldSpeak(boolean personDetected,
                                      boolean voiceEnabled,
                                      boolean ttsReady,
                                      long nowMs,
                                      long lastSpokenMs,
                                      long cooldownMs) {
        if (!personDetected || !voiceEnabled || !ttsReady) return false;
        long safeCooldown = cooldownMs < 0 ? DEFAULT_VOICE_COOLDOWN_MS : cooldownMs;
        return lastSpokenMs <= 0L || (nowMs - lastSpokenMs) >= safeCooldown;
    }

    public static final class Detection {
        public final String label;
        public final float score;
        public final float left;
        public final float top;
        public final float right;
        public final float bottom;

        public Detection(@NonNull String label, float score,
                         float left, float top, float right, float bottom) {
            this.label = label;
            this.score = score;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }
    }
}