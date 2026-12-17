package com.roadguard360.app.models;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.roadguard360.app.R;

/**
 * The hazard and report categories supported by the local store. The enum name
 * is written to the database; label resources are only used for display.
 */
public enum HazardCategory {

    POTHOLE(R.string.category_pothole),
    DAMAGED_ROAD(R.string.category_damaged_road),
    DANGEROUS_TURN(R.string.category_dangerous_turn),
    POOR_LIGHTING(R.string.category_poor_lighting),
    OBSTACLE(R.string.category_obstacle),
    OTHER(R.string.category_other);

    @StringRes
    private final int labelRes;

    HazardCategory(@StringRes int labelRes) {
        this.labelRes = labelRes;
    }

    @StringRes
    public int labelRes() {
        return labelRes;
    }

    /**
     * Converts a stored value defensively. An unknown or corrupted value is
     * shown as {@link #OTHER} instead of crashing a list screen.
     */
    @NonNull
    public static HazardCategory fromStored(String value) {
        if (value != null) {
            for (HazardCategory category : values()) {
                if (category.name().equals(value)) {
                    return category;
                }
            }
        }
        return OTHER;
    }
}
