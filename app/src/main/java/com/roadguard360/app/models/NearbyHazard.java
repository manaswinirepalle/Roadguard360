package com.roadguard360.app.models;

import androidx.annotation.NonNull;

import com.roadguard360.app.database.entity.SavedHazard;

/**
 * A locally saved hazard paired with a distance calculated on this device.
 * This object never represents a network result or a generated sample.
 */
public final class NearbyHazard {

    @NonNull
    public final SavedHazard hazard;
    @NonNull
    public final HazardCategory category;
    @NonNull
    public final VerificationStatus verification;
    public final float distanceM;
    public final long updatedAt;

    public NearbyHazard(
            @NonNull SavedHazard hazard,
            @NonNull HazardCategory category,
            @NonNull VerificationStatus verification,
            float distanceM,
            long updatedAt) {
        this.hazard = hazard;
        this.category = category;
        this.verification = verification;
        this.distanceM = distanceM;
        this.updatedAt = updatedAt;
    }
}
