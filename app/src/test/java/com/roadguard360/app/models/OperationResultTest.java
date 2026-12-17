package com.roadguard360.app.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OperationResultTest {

    @Test
    public void successCarriesValue() {
        OperationResult<Long> result = OperationResult.success(42L);

        assertTrue(result.isSuccess());
        assertEquals(OperationResult.Outcome.SUCCESS, result.outcome());
        assertEquals(Long.valueOf(42L), result.value());
        assertNull(result.errorMessage());
    }

    @Test
    public void duplicateIsNotSuccessButCarriesExistingId() {
        OperationResult<Long> result = OperationResult.duplicate(7L);

        assertFalse(result.isSuccess());
        assertEquals(OperationResult.Outcome.DUPLICATE, result.outcome());
        assertEquals(Long.valueOf(7L), result.value());
        assertNull(result.errorMessage());
    }

    @Test
    public void failureCarriesMessageAndNoValue() {
        OperationResult<Long> result = OperationResult.failure("Local storage is unavailable.");

        assertFalse(result.isSuccess());
        assertEquals(OperationResult.Outcome.FAILURE, result.outcome());
        assertNull(result.value());
        assertNotNull(result.errorMessage());
    }

    @Test
    public void unknownStoredCategoryFallsBackSafely() {
        assertEquals(HazardCategory.OTHER, HazardCategory.fromStored("NOT_A_REAL_VALUE"));
        assertEquals(HazardCategory.OTHER, HazardCategory.fromStored(null));
        assertEquals(HazardCategory.POTHOLE, HazardCategory.fromStored("POTHOLE"));
    }

    @Test
    public void unknownStoredSyncStatusFallsBackSafely() {
        assertEquals(ReportSyncStatus.UNKNOWN, ReportSyncStatus.fromStored("BROKEN"));
        assertEquals(ReportSyncStatus.UNKNOWN, ReportSyncStatus.fromStored(null));
        assertEquals(ReportSyncStatus.PENDING, ReportSyncStatus.fromStored("PENDING"));
    }
}
