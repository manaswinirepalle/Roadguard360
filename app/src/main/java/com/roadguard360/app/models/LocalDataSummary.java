package com.roadguard360.app.models;

/**
 * Snapshot of everything stored on this device. Future modules can use this
 * instead of running their own count queries.
 */
public final class LocalDataSummary {

    private final int savedHazards;
    private final int offlineRoutes;
    private final int pendingReports;
    private final boolean safetyProfileAvailable;
    private final long lastUpdatedAt;

    public LocalDataSummary(
            int savedHazards,
            int offlineRoutes,
            int pendingReports,
            boolean safetyProfileAvailable,
            long lastUpdatedAt) {
        this.savedHazards = savedHazards;
        this.offlineRoutes = offlineRoutes;
        this.pendingReports = pendingReports;
        this.safetyProfileAvailable = safetyProfileAvailable;
        this.lastUpdatedAt = lastUpdatedAt;
    }

    public static LocalDataSummary empty() {
        return new LocalDataSummary(0, 0, 0, false, 0L);
    }

    public int savedHazards() {
        return savedHazards;
    }

    public int offlineRoutes() {
        return offlineRoutes;
    }

    public int pendingReports() {
        return pendingReports;
    }

    public boolean safetyProfileAvailable() {
        return safetyProfileAvailable;
    }

    /** Epoch millis of the newest hazard, route or report update; 0 if none. */
    public long lastUpdatedAt() {
        return lastUpdatedAt;
    }

    public boolean hasAnyLocalData() {
        return savedHazards > 0
                || offlineRoutes > 0
                || pendingReports > 0
                || safetyProfileAvailable;
    }
}
