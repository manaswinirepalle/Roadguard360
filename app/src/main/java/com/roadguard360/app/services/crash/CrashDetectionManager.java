package com.roadguard360.app.services.crash;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Foreground-only crash candidate monitor. It reads accelerometer/gyroscope while active.
 * No background service. No fake readings.
 */
public final class CrashDetectionManager implements SensorEventListener {

    public static final class State {
        public final boolean supported;
        public final boolean accelerometerAvailable;
        public final boolean gyroscopeAvailable;
        public final boolean monitoring;
        public final String message;
        public final CrashSignalEvaluator.Decision lastDecision;
        public State(boolean supported, boolean acc, boolean gyro, boolean monitoring, String message,
                     @Nullable CrashSignalEvaluator.Decision lastDecision) {
            this.supported = supported; this.accelerometerAvailable = acc; this.gyroscopeAvailable = gyro;
            this.monitoring = monitoring; this.message = message; this.lastDecision = lastDecision;
        }
    }

    public interface Listener {
        void onCrashCandidate(@NonNull CrashSignalEvaluator.Decision decision);
    }

    private final Context appContext;
    private final SensorManager sensorManager;
    private volatile CrashSignalEvaluator evaluator;
    private final MutableLiveData<State> stateLive = new MutableLiveData<>();
    private volatile Listener listener;
    private boolean monitoring;

    public CrashDetectionManager(@NonNull Context context) {
        appContext = context.getApplicationContext();
        sensorManager = (SensorManager) appContext.getSystemService(Context.SENSOR_SERVICE);
        evaluator = buildEvaluatorFromPreferences();
        stateLive.setValue(currentState("Crash monitoring is off."));
    }

    public LiveData<State> state() { return stateLive; }

    public void setListener(@Nullable Listener listener) { this.listener = listener; }

    public boolean isMonitoring() { return monitoring; }

    public synchronized boolean start() {
        refreshEvaluatorConfig();
        if (sensorManager == null) {
            stateLive.setValue(currentState("Sensors are not available on this device."));
            return false;
        }
        Sensor accel = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (accel == null) {
            stateLive.setValue(currentState("Accelerometer is not available. Crash detection cannot run."));
            return false;
        }
        stopInternal(false);
        boolean accelOk = sensorManager.registerListener(this, accel, SensorManager.SENSOR_DELAY_GAME);
        Sensor gyro = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        boolean gyroOk = false;
        if (gyro != null) {
            gyroOk = sensorManager.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME);
        }
        monitoring = accelOk;
        if (!accelOk) {
            stateLive.setValue(currentState("Could not start accelerometer. Crash detection is unavailable."));
            return false;
        }
        String msg = gyroOk
                ? "Monitoring active (accelerometer + gyroscope). Foreground only."
                : "Monitoring active (accelerometer only). Gyroscope unavailable; detection is less informed.";
        stateLive.setValue(currentState(msg));
        return true;
    }

    public synchronized void stop() { stopInternal(true); }

    private void stopInternal(boolean emitState) {
        if (sensorManager != null) {
            try { sensorManager.unregisterListener(this); } catch (Exception ignored) { }
        }
        monitoring = false;
        if (emitState) stateLive.setValue(currentState("Crash monitoring stopped."));
    }

    public synchronized void updateConfigFromPreferences() {
        if (!monitoring) refreshEvaluatorConfig();
        // While monitoring, thresholds are applied on the next start to avoid
        // changing detection behaviour mid-stream.
    }

    private void refreshEvaluatorConfig() {
        evaluator = buildEvaluatorFromPreferences();
    }

    private CrashSignalEvaluator buildEvaluatorFromPreferences() {
        CrashPreferences prefs = new CrashPreferences(appContext);
        CrashSignalEvaluator.Config config = new CrashSignalEvaluator.Config();
        config.impactG = prefs.getImpactG();
        config.countdownSeconds = prefs.getCountdownSeconds();
        return new CrashSignalEvaluator(config);
    }

    public CrashSignalEvaluator evaluator() { return evaluator; }

    private State currentState(String message) {
        boolean hasSm = sensorManager != null;
        boolean acc = hasSm && sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        boolean gyro = hasSm && sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null;
        return new State(hasSm && acc, acc, gyro, monitoring, message, null);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.values == null || event.values.length < 3) return;
        if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            evaluator.onGyroscope(event.values[0], event.values[1], event.values[2],
                    event.timestamp / 1_000_000L);
            return;
        }
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            CrashSignalEvaluator.Decision decision = evaluator.evaluateAccelerometer(
                    event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000L);
            if (decision.trigger) {
                stateLive.postValue(new State(true, true,
                        sensorManager != null && sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
                        monitoring, "Possible crash detected. Confirm you are safe.", decision));
                Listener l = listener;
                if (l != null) l.onCrashCandidate(decision);
            }
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
}
