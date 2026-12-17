package com.roadguard360.app.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.common.ops.CastOp;
import org.tensorflow.lite.support.common.ops.NormalizeOp;
import org.tensorflow.lite.support.image.ImageProcessor;
import org.tensorflow.lite.support.image.TensorImage;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * On-device helmet/PPE detector for the bundled YOLO-style TensorFlow Lite model.
 * No network, no face analysis and no synthetic detections. The model is accepted
 * only after its asset, labels and tensor shapes pass explicit runtime checks.
 */
public final class HelmetModelDetectorHelper {

    public static final String DEFAULT_MODEL_ASSET = "helmet_ppe_model.tflite";
    public static final String DEFAULT_LABEL_ASSET = "helmet_ppe_labels.txt";

    private static final String TAG = "HelmetModelDetector";
    private static final long MIN_FRAME_INTERVAL_MS = 250L;
    private static final float NMS_IOU_THRESHOLD = 0.5f;

    public interface Listener {
        void onResults(@NonNull Result result);

        void onError(@NonNull String message);
    }

    public static final class Result {
        public final List<HelmetDetection.Detection> detections;
        public final Set<String> labelsSeen;
        public final int inputWidth;
        public final int inputHeight;
        public final long inferenceMs;

        Result(@NonNull List<HelmetDetection.Detection> detections,
               @NonNull Set<String> labelsSeen,
               int inputWidth,
               int inputHeight,
               long inferenceMs) {
            this.detections = detections;
            this.labelsSeen = labelsSeen;
            this.inputWidth = inputWidth;
            this.inputHeight = inputHeight;
            this.inferenceMs = inferenceMs;
        }
    }

    private final Context appContext;
    private final Listener listener;
    private final String modelAsset;
    private final String labelAsset;
    private final float scoreThreshold;
    private final Set<String> labelsSeen = new HashSet<>();

    private Interpreter interpreter;
    private List<String> labels = Collections.emptyList();
    private int inputWidth;
    private int inputHeight;
    private int outputChannels;
    private int outputAnchors;
    private long lastFrameMs;

    public HelmetModelDetectorHelper(@NonNull Context context,
                                     @NonNull String modelAsset,
                                     @NonNull String labelAsset,
                                     float scoreThreshold,
                                     @NonNull Listener listener) {
        this.appContext = context.getApplicationContext();
        this.modelAsset = modelAsset;
        this.labelAsset = labelAsset;
        this.scoreThreshold = scoreThreshold;
        this.listener = listener;
    }

    public synchronized void setup() throws IOException {
        if (interpreter != null) {
            return;
        }
        labels = loadLabels(labelAsset);
        if (!supportsHelmetClasses()) {
            throw new IOException("Bundled labels do not include helmet and no-helmet classes.");
        }

        Interpreter created = null;
        try {
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors())));
            created = new Interpreter(FileUtil.loadMappedFile(appContext, modelAsset), options);
            int[] inputShape = created.getInputTensor(0).shape();
            int[] outputShape = created.getOutputTensor(0).shape();
            DataType inputType = created.getInputTensor(0).dataType();
            DataType outputType = created.getOutputTensor(0).dataType();

            if (inputShape.length != 4 || inputShape[0] != 1 || inputShape[3] != 3) {
                throw new IOException("Unsupported model input shape; expected [1, height, width, 3].");
            }
            if (outputShape.length != 3 || outputShape[0] != 1
                    || outputShape[1] <= 4 || outputShape[2] <= 0) {
                throw new IOException("Unsupported model output shape; expected [1, classes+4, anchors].");
            }
            if (inputType != DataType.FLOAT32 || outputType != DataType.FLOAT32) {
                throw new IOException("Unsupported model tensor type; expected FLOAT32.");
            }
            if (labels.size() != outputShape[1] - 4) {
                throw new IOException("Label count does not match the model output channels.");
            }

            inputWidth = inputShape[2];
            inputHeight = inputShape[1];
            outputChannels = outputShape[1];
            outputAnchors = outputShape[2];
            interpreter = created;
            created = null;
        } finally {
            if (created != null) {
                created.close();
            }
        }
    }

    public synchronized boolean isReady() {
        return interpreter != null;
    }

    public synchronized boolean supportsHelmetClasses() {
        boolean hasHelmet = false;
        boolean hasNoHelmet = false;
        for (String label : labels) {
            String normalized = label.toLowerCase(Locale.US).trim();
            if (normalized.equals("helmet")) {
                hasHelmet = true;
            }
            if (normalized.equals("no-helmet") || normalized.equals("no_helmet")
                    || normalized.equals("no helmet")) {
                hasNoHelmet = true;
            }
        }
        return hasHelmet && hasNoHelmet;
    }

    @Nullable
    public synchronized Result detect(@NonNull Bitmap bitmap, int rotationDegrees) {
        Interpreter active = interpreter;
        if (active == null) {
            return null;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastFrameMs < MIN_FRAME_INTERVAL_MS) {
            return null;
        }
        lastFrameMs = now;

        Bitmap rotated = null;
        Bitmap scaled = null;
        try {
            Matrix matrix = new Matrix();
            matrix.postRotate(rotationDegrees);
            rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            scaled = Bitmap.createScaledBitmap(rotated, inputWidth, inputHeight, false);

            TensorImage image = new TensorImage(DataType.FLOAT32);
            image.load(scaled);
            ImageProcessor processor = new ImageProcessor.Builder()
                    .add(new NormalizeOp(0f, 255f))
                    .add(new CastOp(DataType.FLOAT32))
                    .build();
            TensorImage processed = processor.process(image);

            TensorBuffer output = TensorBuffer.createFixedSize(
                    new int[]{1, outputChannels, outputAnchors}, DataType.FLOAT32);
            long start = SystemClock.uptimeMillis();
            active.run(processed.getBuffer(), output.getBuffer());
            long inferenceMs = SystemClock.uptimeMillis() - start;

            List<HelmetDetection.Detection> detections = YoloOutputDecoder.decode(
                    output.getFloatArray(),
                    new int[]{1, outputChannels, outputAnchors},
                    labels,
                    scoreThreshold,
                    NMS_IOU_THRESHOLD);
            for (HelmetDetection.Detection detection : detections) {
                labelsSeen.add(detection.label.toLowerCase(Locale.US));
            }
            Result result = new Result(
                    Collections.unmodifiableList(new ArrayList<>(detections)),
                    Collections.unmodifiableSet(new HashSet<>(labelsSeen)),
                    inputWidth,
                    inputHeight,
                    inferenceMs);
            listener.onResults(result);
            return result;
        } catch (Exception e) {
            Log.e(TAG, "Helmet detection failed", e);
            listener.onError("Detection error: " + e.getClass().getSimpleName());
            return null;
        } finally {
            if (scaled != null && scaled != rotated && scaled != bitmap) {
                scaled.recycle();
            }
            if (rotated != null && rotated != bitmap) {
                rotated.recycle();
            }
        }
    }

    @NonNull
    public synchronized Set<String> getLabelsSeen() {
        return Collections.unmodifiableSet(new HashSet<>(labelsSeen));
    }

    public synchronized void clear() {
        if (interpreter != null) {
            try {
                interpreter.close();
            } catch (Exception ignored) {
                // Release is best-effort; the screen is already going away.
            }
            interpreter = null;
        }
    }

    @NonNull
    private List<String> loadLabels(@NonNull String asset) throws IOException {
        List<String> result = new ArrayList<>();
        try (InputStream stream = appContext.getAssets().open(asset);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    break;
                }
                result.add(trimmed);
            }
        } catch (IOException e) {
            throw new IOException("Label asset missing: " + asset, e);
        }
        if (result.isEmpty()) {
            throw new IOException("Label asset is empty: " + asset);
        }
        return Collections.unmodifiableList(result);
    }
}
