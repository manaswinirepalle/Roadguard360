package com.roadguard360.app.services;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HelmetDetectionTest {

    @Test
    public void noVerifiedModel_returnsModelUnavailable() {
        HelmetDetection.Config config = new HelmetDetection.Config();
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Assessment a = detector.assess(Collections.emptyList(), false);
        assertEquals(HelmetDetection.Status.MODEL_UNAVAILABLE, a.status);
    }

    @Test
    public void personAndMotorcycleWithHelmet_associatesHelmet() {
        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 1;
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Detection person = new HelmetDetection.Detection("person", 0.9f, new HelmetDetection.Box(100, 100, 220, 380));
        HelmetDetection.Detection bike = new HelmetDetection.Detection("motorcycle", 0.9f, new HelmetDetection.Box(60, 220, 320, 420));
        HelmetDetection.Detection helmet = new HelmetDetection.Detection("helmet", 0.9f, new HelmetDetection.Box(120, 90, 180, 150));
        HelmetDetection.Assessment a = detector.assess(Arrays.asList(person, bike, helmet), true);
        assertEquals(HelmetDetection.Status.HELMET_DETECTED, a.status);
    }

    @Test
    public void personAndMotorcycleWithNoHelmet_possibleViolation() {
        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 1;
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Detection person = new HelmetDetection.Detection("person", 0.9f, new HelmetDetection.Box(100, 100, 220, 380));
        HelmetDetection.Detection bike = new HelmetDetection.Detection("motorcycle", 0.9f, new HelmetDetection.Box(60, 220, 320, 420));
        HelmetDetection.Detection noHelmet = new HelmetDetection.Detection("no_helmet", 0.9f, new HelmetDetection.Box(120, 90, 180, 150));
        HelmetDetection.Assessment a = detector.assess(Arrays.asList(person, bike, noHelmet), true);
        assertEquals(HelmetDetection.Status.POSSIBLE_VIOLATION, a.status);
    }

    @Test
    public void unrelatedHelmetFarAway_isUnableToDetermine() {
        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 1;
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Detection person = new HelmetDetection.Detection("person", 0.9f, new HelmetDetection.Box(100, 100, 220, 380));
        HelmetDetection.Detection bike = new HelmetDetection.Detection("motorcycle", 0.9f, new HelmetDetection.Box(60, 220, 320, 420));
        HelmetDetection.Detection helmet = new HelmetDetection.Detection("helmet", 0.9f, new HelmetDetection.Box(500, 10, 560, 70)); // unrelated
        HelmetDetection.Assessment a = detector.assess(Arrays.asList(person, bike, helmet), true);
        assertEquals(HelmetDetection.Status.UNABLE_TO_DETERMINE, a.status);
    }

    @Test
    public void hyphenatedNoHelmetLabel_isRecognizedAsViolationClass() {
        assertTrue(HelmetDetection.isNoHelmet("no-helmet"));
        assertFalse(HelmetDetection.isHelmet("no-helmet"));

        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 1;
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Detection person = new HelmetDetection.Detection("person", 0.9f, new HelmetDetection.Box(100, 100, 220, 380));
        HelmetDetection.Detection bike = new HelmetDetection.Detection("motorcycle", 0.9f, new HelmetDetection.Box(60, 220, 320, 420));
        HelmetDetection.Detection noHelmet = new HelmetDetection.Detection("no-helmet", 0.9f, new HelmetDetection.Box(120, 90, 180, 150));
        HelmetDetection.Assessment a = detector.assess(Arrays.asList(person, bike, noHelmet), true);
        assertEquals(HelmetDetection.Status.POSSIBLE_VIOLATION, a.status);
    }

    @Test
    public void smoothing_preventsSingleFrameFlip() {
        HelmetDetection.Config config = new HelmetDetection.Config();
        config.smoothingWindow = 3;
        HelmetDetection detector = new HelmetDetection(config);
        HelmetDetection.Detection person = new HelmetDetection.Detection("person", 0.9f, new HelmetDetection.Box(100, 100, 220, 380));
        HelmetDetection.Detection bike = new HelmetDetection.Detection("motorcycle", 0.9f, new HelmetDetection.Box(60, 220, 320, 420));
        HelmetDetection.Detection helmet = new HelmetDetection.Detection("helmet", 0.9f, new HelmetDetection.Box(120, 90, 180, 150));
        HelmetDetection.Detection noHelmet = new HelmetDetection.Detection("no_helmet", 0.9f, new HelmetDetection.Box(120, 90, 180, 150));

        HelmetDetection.Assessment a1 = detector.assess(Arrays.asList(person, bike, helmet), true);
        HelmetDetection.Assessment a2 = detector.assess(Arrays.asList(person, bike, noHelmet), true); // noisy frame
        HelmetDetection.Assessment a3 = detector.assess(Arrays.asList(person, bike, helmet), true);
        assertEquals(HelmetDetection.Status.HELMET_DETECTED, a1.status);
        // should not jump to violation from one noisy frame
        assertTrue(a2.status == HelmetDetection.Status.HELMET_DETECTED || a2.status == HelmetDetection.Status.UNABLE_TO_DETERMINE);
        // after stable evidence returns, should not be a violation
        assertTrue(a3.status == HelmetDetection.Status.HELMET_DETECTED || a3.status == HelmetDetection.Status.UNABLE_TO_DETERMINE);
    }
}