package com.roadguard360.app.models;

/**
 * Where a hazard record came from. Module 02 only writes
 * {@link #RIDER_REPORT}; the other values reserve room for a future verified
 * offline pack without a database migration.
 */
public enum ReportSource {
    RIDER_REPORT,
    OFFLINE_PACK,
    IMPORTED
}
