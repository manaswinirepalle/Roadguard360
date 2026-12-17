package com.roadguard360.app.data;

import android.os.Handler;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.HazardDao;
import com.roadguard360.app.database.dao.ReportDao;
import com.roadguard360.app.database.dao.RouteDao;
import com.roadguard360.app.database.dao.SafetyProfileDao;
import com.roadguard360.app.models.LocalDataSummary;

import java.util.concurrent.Executor;

/**
 * Answers the local-data questions future modules need without exposing
 * database details. Counts come from Room LiveData; the "last updated" time is
 * refreshed on the background executor when any count changes.
 */
public final class LocalDataSummaryRepository {

    private final HazardDao hazardDao;
    private final RouteDao routeDao;
    private final ReportDao reportDao;
    private final SafetyProfileDao profileDao;
    private final Executor databaseExecutor;
    private final Handler mainHandler;
    private final MediatorLiveData<LocalDataSummary> summary =
            new MediatorLiveData<>(LocalDataSummary.empty());

    private int savedHazards;
    private int offlineRoutes;
    private int pendingReports;
    private boolean safetyProfileAvailable;
    private long lastUpdatedAt;

    public LocalDataSummaryRepository(
            AppDatabase database,
            Executor databaseExecutor,
            Handler mainHandler) {
        hazardDao = database.hazardDao();
        routeDao = database.routeDao();
        reportDao = database.reportDao();
        profileDao = database.safetyProfileDao();
        this.databaseExecutor = databaseExecutor;
        this.mainHandler = mainHandler;

        summary.addSource(hazardDao.observeCount(), count -> {
            savedHazards = safeCount(count);
            publishAndRefreshTime();
        });
        summary.addSource(routeDao.observeAvailableCount(), count -> {
            offlineRoutes = safeCount(count);
            publishAndRefreshTime();
        });
        summary.addSource(reportDao.observeCount(), count -> {
            pendingReports = safeCount(count);
            publishAndRefreshTime();
        });
        summary.addSource(profileDao.observe(), profile -> {
            safetyProfileAvailable = profile != null;
            publishAndRefreshTime();
        });
    }

    public LiveData<LocalDataSummary> observeSummary() {
        return summary;
    }

    /** One-shot read for callers that are not observing the UI lifecycle. */
    public void loadSummary(RepositoryCallback<LocalDataSummary> callback) {
        databaseExecutor.execute(() -> {
            LocalDataSummary value = readSummaryNow();
            mainHandler.post(() -> callback.onResult(
                    com.roadguard360.app.models.OperationResult.success(value)));
        });
    }

    private void publishAndRefreshTime() {
        summary.setValue(new LocalDataSummary(
                savedHazards,
                offlineRoutes,
                pendingReports,
                safetyProfileAvailable,
                lastUpdatedAt));
        databaseExecutor.execute(() -> {
            long latest = readLatestUpdate();
            mainHandler.post(() -> {
                if (latest != lastUpdatedAt) {
                    lastUpdatedAt = latest;
                    summary.setValue(new LocalDataSummary(
                            savedHazards,
                            offlineRoutes,
                            pendingReports,
                            safetyProfileAvailable,
                            lastUpdatedAt));
                }
            });
        });
    }

    private LocalDataSummary readSummaryNow() {
        int hazards = hazardDao.countNow();
        int routes = routeDao.availableCountNow();
        int reports = reportDao.countNow();
        boolean profile = profileDao.countNow() > 0;
        long latest = readLatestUpdate();
        return new LocalDataSummary(hazards, routes, reports, profile, latest);
    }

    private long readLatestUpdate() {
        return max(
                hazardDao.maxLastUpdatedAt(),
                routeDao.maxLastUpdatedAt(),
                reportDao.maxCreatedAt());
    }

    private static int safeCount(Integer count) {
        return count == null ? 0 : count;
    }

    private static long max(Long... values) {
        long result = 0L;
        for (Long value : values) {
            if (value != null && value > result) {
                result = value;
            }
        }
        return result;
    }
}
