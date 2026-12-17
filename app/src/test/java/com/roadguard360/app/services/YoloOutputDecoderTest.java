package com.roadguard360.app.services;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

/** JVM tests for model-output decoding only; no on-device inference is claimed. */
public class YoloOutputDecoderTest {

    private static final List<String> LABELS =
            Arrays.asList("helmet", "no-helmet", "no-vest", "person", "vest");

    @Test
    public void decodesHelmetCandidateWithNormalizedBox() {
        float[] output = output(2,
                candidate(0, "helmet", 0.91f, 0.50f, 0.40f, 0.20f, 0.18f));

        List<HelmetDetection.Detection> detections =
                YoloOutputDecoder.decode(output, shape(2), LABELS, 0.5f, 0.5f);

        assertEquals(1, detections.size());
        HelmetDetection.Detection detection = detections.get(0);
        assertEquals("helmet", detection.label);
        assertEquals(0.91f, detection.score, 0.0001f);
        assertEquals(0.40f, detection.box.left, 0.0001f);
        assertEquals(0.31f, detection.box.top, 0.0001f);
        assertEquals(0.60f, detection.box.right, 0.0001f);
        assertEquals(0.49f, detection.box.bottom, 0.0001f);
    }

    @Test
    public void rejectsLowConfidenceAndOutOfRangeBoxes() {
        float[] output = output(3,
                candidate(0, "helmet", 0.40f, 0.50f, 0.50f, 0.20f, 0.20f),
                candidate(1, "no-helmet", 0.90f, 2.00f, 0.50f, 0.20f, 0.20f),
                candidate(2, "person", 0.88f, 0.50f, 0.50f, 0.10f, 0.10f));

        List<HelmetDetection.Detection> detections =
                YoloOutputDecoder.decode(output, shape(3), LABELS, 0.5f, 0.5f);

        assertEquals(1, detections.size());
        assertEquals("person", detections.get(0).label);
    }

    @Test
    public void suppressesOverlappingBoxesRegardlessOfLabel() {
        float[] output = output(4,
                candidate(0, "helmet", 0.90f, 0.50f, 0.50f, 0.20f, 0.20f),
                candidate(1, "helmet", 0.80f, 0.50f, 0.50f, 0.20f, 0.20f),
                candidate(2, "person", 0.85f, 0.85f, 0.85f, 0.10f, 0.10f),
                candidate(3, "no-helmet", 0.70f, 0.10f, 0.10f, 0.10f, 0.10f));

        List<HelmetDetection.Detection> detections =
                YoloOutputDecoder.decode(output, shape(4), LABELS, 0.5f, 0.5f);

        assertEquals(3, detections.size());
        assertEquals("helmet", detections.get(0).label);
        assertEquals("person", detections.get(1).label);
        assertEquals("no-helmet", detections.get(2).label);
    }

    @Test
    public void labelCountMustMatchModelChannels() {
        try {
            YoloOutputDecoder.decode(
                    new float[(4 + LABELS.size()) * 2],
                    new int[]{1, 4 + LABELS.size(), 2},
                    Arrays.asList("helmet"),
                    0.5f,
                    0.5f);
            fail("Expected mismatched labels to be rejected");
        } catch (IllegalArgumentException expected) {
            // Expected: an incorrect label file must not silently change results.
        }
    }

    private static int[] shape(int anchors) {
        return new int[]{1, 4 + LABELS.size(), anchors};
    }

    private static float[] output(int anchors, Candidate... candidates) {
        int channels = 4 + LABELS.size();
        float[] output = new float[channels * anchors];
        for (Candidate candidate : candidates) {
            int classIndex = LABELS.indexOf(candidate.label);
            if (classIndex < 0) {
                throw new IllegalArgumentException("Unknown test label: " + candidate.label);
            }
            output[candidate.anchor] = candidate.cx;
            output[candidate.anchor + anchors] = candidate.cy;
            output[candidate.anchor + 2 * anchors] = candidate.width;
            output[candidate.anchor + 3 * anchors] = candidate.height;
            output[candidate.anchor + (4 + classIndex) * anchors] = candidate.score;
        }
        return output;
    }

    private static Candidate candidate(int anchor, String label, float score,
                                       float cx, float cy, float width, float height) {
        return new Candidate(anchor, label, score, cx, cy, width, height);
    }

    private static final class Candidate {
        final int anchor;
        final String label;
        final float score;
        final float cx;
        final float cy;
        final float width;
        final float height;

        Candidate(int anchor, String label, float score,
                  float cx, float cy, float width, float height) {
            this.anchor = anchor;
            this.label = label;
            this.score = score;
            this.cx = cx;
            this.cy = cy;
            this.width = width;
            this.height = height;
        }
    }
}
