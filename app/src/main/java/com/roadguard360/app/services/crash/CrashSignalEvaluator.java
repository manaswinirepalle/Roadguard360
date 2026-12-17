package com.roadguard360.app.services.crash;

import android.hardware.Sensor;
import android.hardware.SensorManager;

import androidx.annotation.Nullable;

import java.util.Arrays;

/**
 * Pure crash-signal evaluator. No Android context/sensors inside so it is unit-testable.
 *
 * <p>Thresholds remain uncalibrated heuristics. This class only reports a possible crash candidate;
 * it is not a validated accident detector and must not initiate an emergency action by itself.</p>
 */
public final class CrashSignalEvaluator {

    public static final float DEFAULT_IMPACT_G = 4.5f;
    public static final float DEFAULT_LINEAR_SPIKE_MPS2 = 18f;
    public static final float DEFAULT_ROTATION_RAD_PER_SEC = 6.0f;
    public static final long DEFAULT_MIN_INTERVAL_MS = 20_000L;
    public static final long GYROSCOPE_FRESHNESS_MS = 250L;
    private static final long GRAVITY_FILTER_TIME_CONSTANT_MS = 500L;
    public static final int   DEFAULT_COUNTDOWN_SECONDS = 15;
    private static final int IMPACT_WINDOW_SIZE = 3;

    public static final class Config {
        public float impactG = DEFAULT_IMPACT_G;
        public float linearSpikeMps2 = DEFAULT_LINEAR_SPIKE_MPS2;
        public float rotationRadPerSec = DEFAULT_ROTATION_RAD_PER_SEC;
        public long minIntervalMs = DEFAULT_MIN_INTERVAL_MS;
        public int countdownSeconds = DEFAULT_COUNTDOWN_SECONDS;
    }

    public static final class SensorSnapshot {
        public final float accelerationMps2; // magnitude including gravity
        public final float linearDeltaMps2;  // abs(magnitude - gravity)
        public final float rotationRadPerSec; // gyro magnitude, 0 if unavailable
        public SensorSnapshot(float accelerationMps2, float linearDeltaMps2, float rotationRadPerSec) {
            this.accelerationMps2 = accelerationMps2;
            this.linearDeltaMps2 = linearDeltaMps2;
            this.rotationRadPerSec = rotationRadPerSec;
        }
    }

    public static final class Decision {
        public final boolean trigger;
        public final String reason;
        public final SensorSnapshot snapshot;
        public Decision(boolean trigger, String reason, SensorSnapshot snapshot) {
            this.trigger = trigger; this.reason = reason; this.snapshot = snapshot;
        }
    }

    private final Config config;
    private long lastTriggerAtMs = -1L;
    private float lastGyroMagnitudeRadPerSec;
    private long lastGyroscopeAtMs = -1L;
    private final boolean[] impactWindow = new boolean[IMPACT_WINDOW_SIZE];
    private final boolean[] extremeImpactWindow = new boolean[IMPACT_WINDOW_SIZE];
    private int windowIndex;
    private int impactSamples;
    private int extremeImpactSamples;
    private float gravityX;
    private float gravityY;
    private float gravityZ;
    private long lastAccelerometerAtMs = -1L;
    private boolean gravityInitialized;

    public CrashSignalEvaluator(Config config) {
        this.config = config == null ? new Config() : config;
    }

    public void reset() {
        lastTriggerAtMs = -1L;
        lastGyroMagnitudeRadPerSec = 0f;
        lastGyroscopeAtMs = -1L;
        Arrays.fill(impactWindow, false);
        Arrays.fill(extremeImpactWindow, false);
        windowIndex = 0;
        impactSamples = 0;
        extremeImpactSamples = 0;
        gravityInitialized = false;
        lastAccelerometerAtMs = -1L;
    }

    /** Update latest gyro magnitude (rad/s) using the same monotonic clock as accelerometer samples. */
    public void onGyroscope(float x, float y, float z, long nowMs) {
        if (!isFinite(x) || !isFinite(y) || !isFinite(z) || nowMs < 0L) return;
        lastGyroMagnitudeRadPerSec = magnitude(x, y, z);
        lastGyroscopeAtMs = nowMs;
    }

    /** Feed accelerometer event values (m/s^2). */
    public Decision evaluateAccelerometer(float ax, float ay, float az, long nowMs) {
        if (!isFinite(ax) || !isFinite(ay) || !isFinite(az) || nowMs < 0L) {
            return new Decision(false, "invalid-sample", null);
        }
        if (!gravityInitialized || lastAccelerometerAtMs < 0L
                || nowMs - lastAccelerometerAtMs > 2_000L) {
            gravityX = ax;
            gravityY = ay;
            gravityZ = az;
            gravityInitialized = true;
        } else {
            long elapsedMs = Math.max(0L, nowMs - lastAccelerometerAtMs);
            float alpha = (float) elapsedMs
                    / (GRAVITY_FILTER_TIME_CONSTANT_MS + Math.max(1L, elapsedMs));
            gravityX += alpha * (ax - gravityX);
            gravityY += alpha * (ay - gravityY);
            gravityZ += alpha * (az - gravityZ);
        }
        lastAccelerometerAtMs = nowMs;
        float accMag = magnitude(ax, ay, az);
        float linearDelta = magnitude(ax - gravityX, ay - gravityY, az - gravityZ);
        SensorSnapshot snapshot = new SensorSnapshot(accMag, linearDelta, lastGyroMagnitudeRadPerSec);
        return evaluateSnapshot(snapshot, nowMs);
    }

    public Decision evaluateSnapshot(SensorSnapshot snapshot, long nowMs) {
        if (snapshot == null || !isFinite(snapshot.accelerationMps2)
                || !isFinite(snapshot.linearDeltaMps2)
                || !isFinite(snapshot.rotationRadPerSec) || nowMs < 0L) {
            return new Decision(false, "no-sample", snapshot);
        }
        if (lastTriggerAtMs >= 0 && nowMs - lastTriggerAtMs < config.minIntervalMs) {
            return new Decision(false, "cooldown", snapshot);
        }
        boolean impact = snapshot.accelerationMps2 >= config.impactG * SensorManager.GRAVITY_EARTH
                || snapshot.linearDeltaMps2 >= config.linearSpikeMps2;
        boolean extremeImpact = snapshot.accelerationMps2
                >= (config.impactG + 1.5f) * SensorManager.GRAVITY_EARTH;
        impactSamples -= impactWindow[windowIndex] ? 1 : 0;
        extremeImpactSamples -= extremeImpactWindow[windowIndex] ? 1 : 0;
        impactWindow[windowIndex] = impact;
        extremeImpactWindow[windowIndex] = extremeImpact;
        impactSamples += impact ? 1 : 0;
        extremeImpactSamples += extremeImpact ? 1 : 0;
        windowIndex = (windowIndex + 1) % IMPACT_WINDOW_SIZE;

        boolean rotationFresh = lastGyroscopeAtMs >= 0L
                && nowMs >= lastGyroscopeAtMs
                && nowMs - lastGyroscopeAtMs <= GYROSCOPE_FRESHNESS_MS
                && snapshot.rotationRadPerSec >= config.rotationRadPerSec;
        boolean corroboratedImpact = impactSamples >= 2
                && (rotationFresh || extremeImpactSamples >= 2);
        boolean trigger = corroboratedImpact;
        if (trigger) {
            lastTriggerAtMs = nowMs;
            String reason = rotationFresh ? "impact-and-rotation-candidate" : "repeated-extreme-impact-candidate";
            Arrays.fill(impactWindow, false);
            Arrays.fill(extremeImpactWindow, false);
            impactSamples = 0;
            extremeImpactSamples = 0;
            return new Decision(true, reason, snapshot);
        }
        return new Decision(false, "below-threshold", snapshot);
    }

    public long getLastTriggerAtMs() { return lastTriggerAtMs; }

    public static float magnitude(float x, float y, float z) {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static boolean isFinite(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value);
    }

    public static boolean hasRequiredSensor(@Nullable SensorManager sm, int type) {
        return sm != null && sm.getDefaultSensor(type) != null;
    }
}
