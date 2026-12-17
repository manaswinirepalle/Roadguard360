package com.roadguard360.app.services;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure helmet-safety decision logic. No Android camera/model dependencies.
 * It only interprets model detections; it never fabricates detections.
 */
public final class HelmetDetection {

    public enum Status {
        SCANNING,
        HELMET_DETECTED,
        POSSIBLE_VIOLATION,
        UNABLE_TO_DETERMINE,
        MODEL_UNAVAILABLE,
        CAMERA_UNAVAILABLE
    }

    public static final class Box {
        public final float left;
        public final float top;
        public final float right;
        public final float bottom;
        public Box(float left, float top, float right, float bottom) {
            this.left = left; this.top = top; this.right = right; this.bottom = bottom;
        }
        public float width() { return Math.max(0f, right - left); }
        public float height() { return Math.max(0f, bottom - top); }
        public float centerX() { return (left + right) / 2f; }
        public float centerY() { return (top + bottom) / 2f; }
    }

    public static final class Detection {
        public final String label;
        public final float score;
        public final Box box;
        public Detection(@NonNull String label, float score, @NonNull Box box) {
            this.label = label;
            this.score = score;
            this.box = box;
        }
    }

    public static final class Assessment {
        public final Status status;
        public final int riderCount;
        public final int helmetCount;
        public final int noHelmetCount;
        public final String message;
        public Assessment(@NonNull Status status, int riderCount, int helmetCount, int noHelmetCount, @NonNull String message) {
            this.status = status;
            this.riderCount = riderCount;
            this.helmetCount = helmetCount;
            this.noHelmetCount = noHelmetCount;
            this.message = message;
        }
    }

    public static final class Config {
        public float minConfidence = 0.55f;
        public float associationOverlap = 0.15f;
        /** Require this many consecutive frames before changing to a warning/positive state. */
        public int smoothingWindow = 3;
    }

    private final Config config;
    private final List<Status> recent = new ArrayList<>();

    public HelmetDetection(@NonNull Config config) {
        this.config = config;
    }

    public Assessment assess(@Nullable List<Detection> detections, boolean modelSupportsHelmetClasses) {
        if (!modelSupportsHelmetClasses) {
            return new Assessment(Status.MODEL_UNAVAILABLE, 0, 0, 0,
                    "A verified helmet-detection model with required classes is not available.");
        }
        if (detections == null) detections = Collections.emptyList();
        List<Detection> people = new ArrayList<>();
        List<Detection> motorcycles = new ArrayList<>();
        List<Detection> helmets = new ArrayList<>();
        List<Detection> noHelmets = new ArrayList<>();
        for (Detection d : detections) {
            if (d == null || d.label == null) continue;
            if (d.score < config.minConfidence) continue;
            String l = d.label.toLowerCase(Locale.US).trim();
            if (isPerson(l)) people.add(d);
            else if (isMotorcycle(l)) motorcycles.add(d);
            else if (isNoHelmet(l)) noHelmets.add(d);
            else if (isHelmet(l)) helmets.add(d);
        }

        // Select likely riders: person overlapping/near a motorcycle if motorcycle class exists,
        // otherwise treat detected persons as possible riders but remain cautious.
        List<Detection> riders = new ArrayList<>();
        if (!motorcycles.isEmpty()) {
            for (Detection p : people) {
                if (overlapsAny(p.box, motorcycles, 0.05f) || nearAny(p.box, motorcycles)) {
                    riders.add(p);
                }
            }
        } else {
            // No motorcycle evidence; cannot confidently claim two-wheeler rider.
            riders.addAll(people);
        }

        Status raw;
        String message;
        if (riders.isEmpty()) {
            raw = Status.SCANNING;
            message = "No two-wheeler rider clearly detected.";
        } else {
            int helmeted = 0;
            int violating = 0;
            int uncertain = 0;
            for (Detection rider : riders) {
                boolean hasHelmet = hasAssociatedHelmet(rider.box, helmets);
                boolean hasNoHelmet = hasAssociatedNoHelmet(rider.box, noHelmets);
                if (hasNoHelmet && !hasHelmet) {
                    violating++;
                } else if (hasHelmet && !hasNoHelmet) {
                    helmeted++;
                } else {
                    uncertain++;
                }
            }
            if (violating > 0 && uncertain == 0) {
                raw = Status.POSSIBLE_VIOLATION;
                message = "Possible helmet safety issue detected for a rider. This is not a certainty.";
            } else if (helmeted > 0 && violating == 0 && uncertain == 0) {
                raw = Status.HELMET_DETECTED;
                message = "Helmet detected for visible rider(s).";
            } else if (helmeted > 0 && violating > 0) {
                raw = Status.POSSIBLE_VIOLATION;
                message = "At least one rider may be missing a helmet. Check carefully.";
            } else {
                raw = Status.UNABLE_TO_DETERMINE;
                message = "A rider may be present, but helmet use cannot be determined confidently.";
            }
        }

        Status smoothed = smooth(raw);
        int riderCount = riders.size();
        return new Assessment(smoothed, riderCount, helmets.size(), noHelmets.size(), messageFor(smoothed, message));
    }

    private Status smooth(Status raw) {
        recent.add(raw);
        while (recent.size() > Math.max(1, config.smoothingWindow)) {
            recent.remove(0);
        }
        int majority = config.smoothingWindow <= 1 ? 1 : Math.max(2, (config.smoothingWindow + 1) / 2);
        int violationCount = count(recent, Status.POSSIBLE_VIOLATION);
        // Never emit a violation from a single/noisy frame.
        if (raw == Status.POSSIBLE_VIOLATION) {
            return violationCount >= majority ? Status.POSSIBLE_VIOLATION : Status.UNABLE_TO_DETERMINE;
        }
        // If violations have become the majority, keep warning.
        if (violationCount >= majority) {
            return Status.POSSIBLE_VIOLATION;
        }
        // Non-violation states pass through; this avoids blocking valid "helmet detected" while
        // still preventing rapid violation flips.
        return raw;
    }

    private static int count(List<Status> list, Status target) {
        int c = 0;
        for (Status s : list) if (s == target) c++;
        return c;
    }

    private String messageFor(Status status, String rawMessage) {
        switch (status) {
            case POSSIBLE_VIOLATION:
                return "Possible helmet safety issue detected. This is experimental and may be wrong.";
            case HELMET_DETECTED:
                return "Helmet detected for a visible rider.";
            case UNABLE_TO_DETERMINE:
                return "Unable to determine helmet use confidently.";
            case SCANNING:
            case MODEL_UNAVAILABLE:
            case CAMERA_UNAVAILABLE:
            default:
                return rawMessage;
        }
    }

    private boolean hasAssociatedHelmet(Box rider, List<Detection> helmets) {
        Box head = headRegion(rider);
        for (Detection h : helmets) {
            if (intersectionOverSmaller(head, h.box) >= config.associationOverlap) return true;
            if (h.box.centerY() <= rider.centerY() && intersectionOverSmaller(rider, h.box) >= 0.05f) return true;
        }
        return false;
    }

    private boolean hasAssociatedNoHelmet(Box rider, List<Detection> noHelmets) {
        Box head = headRegion(rider);
        for (Detection h : noHelmets) {
            if (intersectionOverSmaller(head, h.box) >= config.associationOverlap) return true;
            if (h.box.centerY() <= rider.centerY() && intersectionOverSmaller(rider, h.box) >= 0.05f) return true;
        }
        return false;
    }

    static Box headRegion(Box rider) {
        float h = rider.height();
        float topBand = Math.max(1f, h * 0.45f);
        float pad = rider.width() * 0.15f;
        return new Box(rider.left - pad, rider.top - h * 0.10f, rider.right + pad, rider.top + topBand);
    }

    static float intersectionOverSmaller(Box a, Box b) {
        float left = Math.max(a.left, b.left);
        float top = Math.max(a.top, b.top);
        float right = Math.min(a.right, b.right);
        float bottom = Math.min(a.bottom, b.bottom);
        float inter = Math.max(0, right - left) * Math.max(0, bottom - top);
        if (inter <= 0) return 0f;
        float areaA = Math.max(1f, a.width() * a.height());
        float areaB = Math.max(1f, b.width() * b.height());
        return inter / Math.min(areaA, areaB);
    }

    static boolean overlapsAny(Box a, List<Detection> others, float min) {
        for (Detection d : others) {
            if (intersectionOverSmaller(a, d.box) >= min) return true;
        }
        return false;
    }

    static boolean nearAny(Box rider, List<Detection> motorcycles) {
        for (Detection m : motorcycles) {
            float dx = m.box.width() * 0.3f;
            float dy = m.box.height() * 0.3f;
            Box grown = new Box(m.box.left - dx, m.box.top - dy, m.box.right + dx, m.box.bottom + dy);
            if (intersects(grown, rider)) return true;
        }
        return false;
    }

    static boolean intersects(Box a, Box b) {
        return a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom;
    }

    static boolean isPerson(String label) {
        return label.equals("person") || label.equals("rider") || label.contains("person");
    }
    static boolean isMotorcycle(String label) {
        return label.equals("motorcycle") || label.equals("motorbike") || label.equals("bike")
                || label.contains("motorcycle") || label.contains("motorbike") || label.equals("bicycle");
    }
    public static boolean isHelmet(String label) {
        return (label.contains("helmet") && !label.contains("no") && !label.contains("without"))
                || label.equals("with_helmet") || label.equals("with helmet") || label.equals("withhelmet");
    }
    static boolean isNoHelmet(String label) {
        return label.contains("no_helmet") || label.contains("no helmet")
                || label.contains("no-helmet") || label.contains("without_helmet")
                || label.contains("without helmet") || label.contains("without-helmet")
                || label.equals("nohelmet") || label.equals("withouthelmet");
    }
}