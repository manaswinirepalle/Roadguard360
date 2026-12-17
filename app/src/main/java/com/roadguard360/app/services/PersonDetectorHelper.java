package com.roadguard360.app.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.image.ops.Rot90Op;
import org.tensorflow.lite.task.core.BaseOptions;
import org.tensorflow.lite.task.vision.detector.Detection;
import org.tensorflow.lite.task.vision.detector.ObjectDetector;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * On-device person detector backed by a bundled TFLite object-detection model.
 * Runs locally only. No frames/images are stored or transmitted.
 */
public final class PersonDetectorHelper {

    public static final String MODEL_ASSET = "people_alert_model.tflite";
    private static final String TAG = "PersonDetectorHelper";
    private static final String PERSON_LABEL = "person";
    // Keep UI responsive on low-end devices.
    private static final int MAX_RESULTS = 5;
    private static final long MIN_FRAME_INTERVAL_MS = 200L;

    public interface Listener {
        void onResults(@NonNull Result result);
        void onError(@NonNull String message);
    }

    public static final class Result {
        public final List<PersonDetectionProcessor.Detection> detections;
        public final int inputWidth;
        public final int inputHeight;
        public final long inferenceMs;

        Result(List<PersonDetectionProcessor.Detection> detections,
               int inputWidth, int inputHeight, long inferenceMs) {
            this.detections = detections;
            this.inputWidth = inputWidth;
            this.inputHeight = inputHeight;
            this.inferenceMs = inferenceMs;
        }

        public boolean hasPerson() {
            return detections != null && !detections.isEmpty();
        }
    }

    private final Context appContext;
    private final Listener listener;
    private final float scoreThreshold;
    private ObjectDetector objectDetector;
    private long lastFrameMs;

    public PersonDetectorHelper(@NonNull Context context,
                                float scoreThreshold,
                                @NonNull Listener listener) {
        this.appContext = context.getApplicationContext();
        this.scoreThreshold = PersonDetectionProcessor.clampThreshold(scoreThreshold);
        this.listener = listener;
    }

    public synchronized void setup() throws IOException {
        if (objectDetector != null) return;
        try {
            // Verify model asset exists before native initialization.
            appContext.getAssets().open(MODEL_ASSET).close();
        } catch (IOException e) {
            throw new IOException("Model asset missing: " + MODEL_ASSET, e);
        }
        BaseOptions baseOptions = BaseOptions.builder()
                .setNumThreads(Math.max(2, Math.min(4,
                        Runtime.getRuntime().availableProcessors())))
                .build();
        ObjectDetector.ObjectDetectorOptions options =
                ObjectDetector.ObjectDetectorOptions.builder()
                        .setBaseOptions(baseOptions)
                        .setScoreThreshold(scoreThreshold)
                        .setMaxResults(MAX_RESULTS)
                        .build();
        objectDetector = ObjectDetector.createFromFileAndOptions(
                appContext, MODEL_ASSET, options);
    }

    public synchronized boolean isReady() {
        return objectDetector != null;
    }

    /**
     * Runs detection. Returns null when frame is throttled or detector is not ready.
     * The bitmap is not retained.
     */
    @Nullable
    public synchronized Result detect(@NonNull Bitmap bitmap, int rotationDegrees) {
        ObjectDetector detector = objectDetector;
        if (detector == null) return null;
        long now = SystemClock.uptimeMillis();
        if (now - lastFrameMs < MIN_FRAME_INTERVAL_MS) {
            return null;
        }
        lastFrameMs = now;
        try {
            TensorImage image = TensorImage.fromBitmap(bitmap);
            ImageProcessor processor = new ImageProcessor.Builder()
                    .add(new Rot90Op(-rotationDegrees / 90))
                    .build();
            image = processor.process(image);
            long start = SystemClock.uptimeMillis();
            List<Detection> raw = detector.detect(image);
            long inferenceMs = SystemClock.uptimeMillis() - start;
            List<PersonDetectionProcessor.Detection> people = new ArrayList<>();
            if (raw != null) {
                for (Detection detection : raw) {
                    if (detection.getCategories() == null || detection.getCategories().isEmpty()) continue;
                    // Use top category; Task library already applies score threshold.
                    org.tensorflow.lite.support.label.Category category = detection.getCategories().get(0);
                    String label = category.getLabel() == null ? "" : category.getLabel();
                    if (!PERSON_LABEL.equalsIgnoreCase(label)) continue;
                    float score = category.getScore();
                    if (score < scoreThreshold) continue;
                    android.graphics.RectF box = detection.getBoundingBox();
                    people.add(new PersonDetectionProcessor.Detection(
                            label, score,
                            box.left, box.top, box.right, box.bottom));
                }
            }
            List<PersonDetectionProcessor.Detection> filtered =
                    PersonDetectionProcessor.filterPeople(people, scoreThreshold);
            Result result = new Result(Collections.unmodifiableList(filtered),
                    image.getWidth(), image.getHeight(), inferenceMs);
            listener.onResults(result);
            return result;
        } catch (Exception e) {
            Log.e(TAG, "Detection failed", e);
            listener.onError("Detection error: " + e.getClass().getSimpleName());
            return null;
        }
    }

    public synchronized void clear() {
        if (objectDetector != null) {
            try {
                objectDetector.close();
            } catch (Exception ignored) {
                // best-effort cleanup
            }
            objectDetector = null;
        }
    }
}