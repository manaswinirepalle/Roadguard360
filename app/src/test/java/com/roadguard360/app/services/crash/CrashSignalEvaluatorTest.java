package com.roadguard360.app.services.crash;

import static org.junit.Assert.*;

import org.junit.Test;

public class CrashSignalEvaluatorTest {

    @Test
    public void normalMovement_doesNotTrigger() {
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(new CrashSignalEvaluator.Config());
        CrashSignalEvaluator.Decision d = evaluator.evaluateAccelerometer(0f, 0f, 9.8f, 1000L);
        assertFalse(d.trigger);
        assertEquals("below-threshold", d.reason);
    }

    @Test
    public void hardImpactAndFreshRotation_requiresRepeatedImpactSamples() {
        CrashSignalEvaluator.Config cfg = new CrashSignalEvaluator.Config();
        cfg.impactG = 4.5f;
        cfg.rotationRadPerSec = 6.0f;
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(cfg);
        evaluator.onGyroscope(7.0f, 1.0f, 0.5f, 5000L);
        CrashSignalEvaluator.Decision first = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(60f, 50f, 7.1f), 5000L);
        assertFalse(first.trigger);
        CrashSignalEvaluator.Decision d = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(60f, 50f, 7.1f), 5020L);
        assertTrue(d.trigger);
        assertEquals("impact-and-rotation-candidate", d.reason);
        assertNotNull(d.snapshot);
        assertTrue(d.snapshot.accelerationMps2 > 50f);
    }

    @Test
    public void impactWithoutGyro_requiresRepeatedExtremeImpact() {
        CrashSignalEvaluator.Config cfg = new CrashSignalEvaluator.Config();
        cfg.impactG = 4.5f;
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(cfg);
        CrashSignalEvaluator.Decision first = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(70f, 60f, 0f), 1000L);
        assertFalse(first.trigger);
        CrashSignalEvaluator.Decision d2 = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(70f, 60f, 0f), 1020L);
        assertTrue(d2.trigger);
        assertEquals("repeated-extreme-impact-candidate", d2.reason);
    }

    @Test
    public void singleSpikeAndStaleGyroscope_doNotTrigger() {
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(new CrashSignalEvaluator.Config());
        evaluator.onGyroscope(8f, 0f, 0f, 1000L);
        CrashSignalEvaluator.Decision single = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(50f, 40f, 8f), 1100L);
        CrashSignalEvaluator.Decision staleFirst = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(50f, 40f, 8f), 1400L);
        CrashSignalEvaluator.Decision staleSecond = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(50f, 40f, 8f), 1420L);
        assertFalse(single.trigger);
        assertFalse(staleFirst.trigger);
        assertFalse(staleSecond.trigger);
    }

    @Test
    public void cooldown_preventsDuplicateTrigger() {
        CrashSignalEvaluator.Config cfg = new CrashSignalEvaluator.Config();
        cfg.minIntervalMs = 20000L;
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(cfg);
        evaluator.onGyroscope(8f, 0f, 0f, 1000L);
        evaluator.evaluateSnapshot(new CrashSignalEvaluator.SensorSnapshot(65f, 55f, 8f), 1000L);
        CrashSignalEvaluator.Decision first = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(65f, 55f, 8f), 1020L);
        assertTrue(first.trigger);
        CrashSignalEvaluator.Decision second = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(65f, 55f, 8f), 5000L);
        assertFalse(second.trigger);
        assertEquals("cooldown", second.reason);
        evaluator.evaluateSnapshot(new CrashSignalEvaluator.SensorSnapshot(65f, 55f, 8f), 25000L);
        CrashSignalEvaluator.Decision third = evaluator.evaluateSnapshot(
                new CrashSignalEvaluator.SensorSnapshot(65f, 55f, 8f), 25020L);
        assertTrue(third.trigger);
    }

    @Test
    public void accelerometerOrientationChange_isFilteredFromLinearSpike() {
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(new CrashSignalEvaluator.Config());
        evaluator.evaluateAccelerometer(0f, 0f, 9.8f, 1000L);
        CrashSignalEvaluator.Decision rotated = evaluator.evaluateAccelerometer(9.8f, 0f, 0f, 1100L);
        assertFalse(rotated.trigger);
        assertTrue(rotated.snapshot.linearDeltaMps2 < CrashSignalEvaluator.DEFAULT_LINEAR_SPIKE_MPS2);
    }

    @Test
    public void missingSensorSnapshot_doesNotCrash() {
        CrashSignalEvaluator evaluator = new CrashSignalEvaluator(new CrashSignalEvaluator.Config());
        CrashSignalEvaluator.Decision d = evaluator.evaluateSnapshot(null, 1000L);
        assertFalse(d.trigger);
        assertEquals("no-sample", d.reason);
    }
}
