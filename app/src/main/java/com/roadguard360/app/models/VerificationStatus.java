package com.roadguard360.app.models;

import androidx.annotation.NonNull;

/**
 * How confident the app is that a saved hazard still exists. New records
 * created on the device start as {@link #UNVERIFIED}.
 */
public enum VerificationStatus {
    UNVERIFIED,
    COMMUNITY_CONFIRMED,
    DISPUTED;

    /**
     * Reads a stored value defensively. Unknown values must never be presented
     * as confirmed.
     */
    @NonNull
    public static VerificationStatus fromStored(String value) {
        if (value != null) {
            for (VerificationStatus status : values()) {
                if (status.name().equals(value)) {
                    return status;
                }
            }
        }
        return UNVERIFIED;
    }
}
