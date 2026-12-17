package com.roadguard360.app.services;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Decodes the raw YOLO-style float output used by the bundled PPE detector.
 * Output layout is {@code [1, channels, anchors]} with four box channels
 * followed by one score per label. Boxes are normalized to [0, 1].
 * This class never invents detections; it only interprets model output.
 */
public final class YoloOutputDecoder {

    private static final int BOX_CHANNELS = 4;

    private YoloOutputDecoder() {
    }

    @NonNull
    public static List<HelmetDetection.Detection> decode(
            @NonNull float[] output,
            @NonNull int[] outputShape,
            @NonNull List<String> labels,
            float confidenceThreshold,
            float iouThreshold) {
        if (outputShape.length != 3 || outputShape[0] != 1) {
            throw new IllegalArgumentException("Expected output shape [1, channels, anchors].");
        }
        int channels = outputShape[1];
        int anchors = outputShape[2];
        if (channels <= BOX_CHANNELS || anchors <= 0) {
            throw new IllegalArgumentException("Invalid detector output dimensions.");
        }
        if (labels.size() != channels - BOX_CHANNELS) {
            throw new IllegalArgumentException(
                    "Label count must equal output channels minus box channels.");
        }
        if (output.length < channels * anchors) {
            throw new IllegalArgumentException("Output buffer is shorter than its declared shape.");
        }

        List<Candidate> candidates = new ArrayList<>();
        for (int anchor = 0; anchor < anchors; anchor++) {
            int bestClass = -1;
            float bestScore = Float.NEGATIVE_INFINITY;
            for (int cls = 0; cls < labels.size(); cls++) {
                float score = output[anchor + (cls + BOX_CHANNELS) * anchors];
                if (score > bestScore) {
                    bestScore = score;
                    bestClass = cls;
                }
            }
            if (bestClass < 0 || bestScore < confidenceThreshold) {
                continue;
            }

            float cx = output[anchor];
            float cy = output[anchor + anchors];
            float width = output[anchor + 2 * anchors];
            float height = output[anchor + 3 * anchors];
            float left = cx - width / 2f;
            float top = cy - height / 2f;
            float right = cx + width / 2f;
            float bottom = cy + height / 2f;
            if (!isNormalized(left) || !isNormalized(top)
                    || !isNormalized(right) || !isNormalized(bottom)) {
                continue;
            }
            if (right <= left || bottom <= top) {
                continue;
            }
            String label = labels.get(bestClass);
            if (label == null || label.trim().isEmpty()) {
                continue;
            }
            candidates.add(new Candidate(
                    label.trim(),
                    bestScore,
                    new HelmetDetection.Box(left, top, right, bottom)));
        }

        candidates.sort(Comparator.comparingDouble((Candidate c) -> c.score).reversed());
        List<Candidate> selected = new ArrayList<>();
        for (Candidate candidate : candidates) {
            boolean suppressed = false;
            for (Candidate kept : selected) {
                // Match the bundled model's upstream YOLO post-processing: suppress
                // overlapping boxes regardless of class, keeping the highest score.
                if (iou(kept.box, candidate.box) >= iouThreshold) {
                    suppressed = true;
                    break;
                }
            }
            if (!suppressed) {
                selected.add(candidate);
            }
        }

        List<HelmetDetection.Detection> result = new ArrayList<>(selected.size());
        for (Candidate candidate : selected) {
            result.add(new HelmetDetection.Detection(candidate.label, candidate.score, candidate.box));
        }
        return Collections.unmodifiableList(result);
    }

    private static boolean isNormalized(float value) {
        return !Float.isNaN(value) && value >= -0.01f && value <= 1.01f;
    }

    private static float iou(@NonNull HelmetDetection.Box a, @NonNull HelmetDetection.Box b) {
        float left = Math.max(a.left, b.left);
        float top = Math.max(a.top, b.top);
        float right = Math.min(a.right, b.right);
        float bottom = Math.min(a.bottom, b.bottom);
        float intersection = Math.max(0f, right - left) * Math.max(0f, bottom - top);
        float areaA = Math.max(0f, a.width() * a.height());
        float areaB = Math.max(0f, b.width() * b.height());
        float union = areaA + areaB - intersection;
        return union <= 0f ? 0f : intersection / union;
    }

    private static final class Candidate {
        final String label;
        final float score;
        final HelmetDetection.Box box;

        Candidate(@NonNull String label, float score, @NonNull HelmetDetection.Box box) {
            this.label = label;
            this.score = score;
            this.box = box;
        }
    }
}
