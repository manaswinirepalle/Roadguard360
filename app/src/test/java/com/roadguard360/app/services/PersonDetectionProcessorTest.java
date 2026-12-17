package com.roadguard360.app.services;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PersonDetectionProcessorTest {

    @Test
    public void filterPeople_keepsOnlyPersonAboveThreshold() {
        List<PersonDetectionProcessor.Detection> input = Arrays.asList(
                new PersonDetectionProcessor.Detection("person", 0.80f, 0, 0, 10, 10),
                new PersonDetectionProcessor.Detection("person", 0.40f, 0, 0, 10, 10),
                new PersonDetectionProcessor.Detection("bottle", 0.99f, 0, 0, 10, 10)
        );

        List<PersonDetectionProcessor.Detection> out = PersonDetectionProcessor.filterPeople(input, 0.55f);

        assertEquals(1, out.size());
        assertEquals("person", out.get(0).label);
        assertEquals(0.80f, out.get(0).score, 0.0001f);
    }

    @Test
    public void shouldSpeak_respectsCooldownAndState() {
        long cooldown = 5000L;
        assertTrue(PersonDetectionProcessor.shouldSpeak(true, true, true, 10_000L, 0L, cooldown));
        assertFalse(PersonDetectionProcessor.shouldSpeak(true, true, true, 12_000L, 10_000L, cooldown));
        assertTrue(PersonDetectionProcessor.shouldSpeak(true, true, true, 15_000L, 10_000L, cooldown));
        assertFalse(PersonDetectionProcessor.shouldSpeak(false, true, true, 15_000L, 10_000L, cooldown));
        assertFalse(PersonDetectionProcessor.shouldSpeak(true, false, true, 15_000L, 10_000L, cooldown));
        assertFalse(PersonDetectionProcessor.shouldSpeak(true, true, false, 15_000L, 10_000L, cooldown));
    }

    @Test
    public void clampThreshold_handlesBadValues() {
        assertEquals(0.55f, PersonDetectionProcessor.clampThreshold(Float.NaN), 0.0001f);
        assertEquals(0.1f, PersonDetectionProcessor.clampThreshold(0.01f), 0.0001f);
        assertEquals(0.95f, PersonDetectionProcessor.clampThreshold(2f), 0.0001f);
        assertEquals(0.7f, PersonDetectionProcessor.clampThreshold(0.7f), 0.0001f);
    }

    @Test
    public void filterPeople_handlesNullOrEmpty() {
        assertTrue(PersonDetectionProcessor.filterPeople(null, 0.5f).isEmpty());
        assertTrue(PersonDetectionProcessor.filterPeople(Collections.emptyList(), 0.5f).isEmpty());
    }

    @Test
    public void centerAttentionZone_usesImageCoordinatesWithoutCallingItDanger() {
        PersonDetectionProcessor.Detection centered =
                new PersonDetectionProcessor.Detection("person", 0.9f, 400, 100, 600, 900);
        PersonDetectionProcessor.Detection left =
                new PersonDetectionProcessor.Detection("person", 0.9f, 50, 100, 250, 900);

        assertTrue(PersonDetectionProcessor.isInCenterAttentionZone(centered, 1000, 1000));
        assertFalse(PersonDetectionProcessor.isInCenterAttentionZone(left, 1000, 1000));
        assertFalse(PersonDetectionProcessor.isInCenterAttentionZone(centered, 0, 1000));
        assertFalse(PersonDetectionProcessor.isInCenterAttentionZone(null, 1000, 1000));
    }
}