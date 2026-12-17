package com.roadguard360.app.services;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.NearbyHazard;
import com.roadguard360.app.models.VerificationStatus;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public final class HazardProximityTest {

    @Test
    public void distanceMeters_samePointIsZero() {
        double distance = HazardProximity.distanceMeters(18.5204, 73.8567, 18.5204, 73.8567);
        assertTrue(distance < 0.01d);
    }

    @Test
    public void distanceMeters_aboutOneHundredMetres() {
        // ~0.0009 degrees latitude is roughly 100m.
        double distance = HazardProximity.distanceMeters(18.5204, 73.8567, 18.5213, 73.8567);
        assertTrue(distance > 80d);
        assertTrue(distance < 120d);
    }

    @Test
    public void findNearby_filtersByRadiusAndSorts() {
        SavedHazard near = SavedHazard.create(HazardCategory.POTHOLE, 18.5209, 73.8567, "Near", 1_700_000_000_000L);
        near.id = 1;
        SavedHazard far = SavedHazard.create(HazardCategory.OBSTACLE, 18.5300, 73.8567, "Far", 1_700_000_000_000L);
        far.id = 2;

        List<NearbyHazard> result = HazardProximity.findNearby(
                Arrays.asList(far, near), 18.5204, 73.8567, 200, 1_700_000_100_000L);

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).hazard.id);
        assertEquals(HazardCategory.POTHOLE, result.get(0).category);
    }

    @Test
    public void evaluate_rejectsInvalidAndOldCoordinates() {
        SavedHazard bad = SavedHazard.create(HazardCategory.OTHER, 999, 73.8, "Bad", 1_700_000_000_000L);
        assertNull(HazardProximity.evaluate(bad, 18.5, 73.8, 1_700_000_100_000L));

        SavedHazard old = SavedHazard.create(HazardCategory.OTHER, 18.5, 73.8, "Old", 1_000_000_000_000L);
        old.lastUpdatedAt = 1_000_000_000_000L;
        assertNull(HazardProximity.evaluate(old, 18.5, 73.8, 1_700_000_000_000L));
    }

    @Test
    public void evaluate_keepsVerificationStatus() {
        SavedHazard hazard = SavedHazard.create(HazardCategory.DANGEROUS_TURN, 18.5205, 73.8567, "Turn", 1_700_000_000_000L);
        hazard.verificationStatus = VerificationStatus.COMMUNITY_CONFIRMED.name();
        NearbyHazard result = HazardProximity.evaluate(hazard, 18.5204, 73.8567, 1_700_000_100_000L);
        assertNotNull(result);
        assertEquals(VerificationStatus.COMMUNITY_CONFIRMED, result.verification);
        assertFalse(result.distanceM < 0f);
    }
}
