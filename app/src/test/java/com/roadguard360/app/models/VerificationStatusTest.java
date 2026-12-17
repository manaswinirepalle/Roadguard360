package com.roadguard360.app.models;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public final class VerificationStatusTest {

    @Test
    public void fromStored_fallsBackToUnverified() {
        assertEquals(VerificationStatus.UNVERIFIED, VerificationStatus.fromStored(null));
        assertEquals(VerificationStatus.UNVERIFIED, VerificationStatus.fromStored("BROKEN"));
        assertEquals(VerificationStatus.COMMUNITY_CONFIRMED,
                VerificationStatus.fromStored("COMMUNITY_CONFIRMED"));
    }
}
