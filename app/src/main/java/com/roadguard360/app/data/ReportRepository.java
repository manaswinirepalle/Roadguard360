package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.ReportDao;
import com.roadguard360.app.database.entity.PendingReport;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.OperationResult;
import com.roadguard360.app.models.ReportSyncStatus;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * Stores road-hazard reports on the device. Reports are saved immediately with
 * a PENDING status and are never uploaded by this module.
 */
public final class ReportRepository extends LocalRepository {

    /** Same category+description within this window is treated as a double tap. */
    static final long DUPLICATE_WINDOW_MS = 30_000L;

    private final ReportDao reportDao;

    public ReportRepository(
            AppDatabase database,
            Executor databaseExecutor,
            Handler mainHandler) {
        super(databaseExecutor, mainHandler);
        reportDao = database.reportDao();
    }

    public LiveData<List<PendingReport>> observeReports() {
        return reportDao.observeAll();
    }

    public LiveData<Integer> observeReportCount() {
        return reportDao.observeCount();
    }

    public LiveData<Integer> observePendingCount() {
        return reportDao.observeCountByStatus(ReportSyncStatus.PENDING.name());
    }

    /**
     * Saves a report locally. Coordinates and image path are optional. The
     * callback receives {@link OperationResult.Outcome#DUPLICATE} when an
     * identical recent report already exists, so the UI can show a calm message
     * without writing a second row.
     */
    public void saveReport(
            @NonNull HazardCategory category,
            @NonNull String description,
            @Nullable Double latitude,
            @Nullable Double longitude,
            @Nullable String localImagePath,
            @Nullable RepositoryCallback<Long> callback) {
        String cleanDescription = description.trim();
        if (cleanDescription.isEmpty()) {
            complete(callback, OperationResult.failure("A short description is required."));
            return;
        }
        if (cleanDescription.length() > 280) {
            complete(callback, OperationResult.failure("Description is too long."));
            return;
        }
        if (!isValidCoordinatePair(latitude, longitude)) {
            complete(callback, OperationResult.failure("Coordinates are outside the valid range."));
            return;
        }

        String cleanImagePath = cleanImagePath(localImagePath);
        long now = System.currentTimeMillis();
        PendingReport report = PendingReport.create(
                category,
                cleanDescription,
                latitude,
                longitude,
                cleanImagePath,
                now);

        runOperation(() -> {
            PendingReport existing = reportDao.findRecentDuplicate(
                    report.reportType,
                    report.description,
                    now - DUPLICATE_WINDOW_MS);
            if (existing != null) {
                return OperationResult.duplicate(existing.id);
            }
            long id = reportDao.insert(report);
            return OperationResult.success(id);
        }, callback);
    }

    /**
     * Updates only the local sync status. A future synchronization module will
     * call this after a real delivery attempt; Module 02 never marks a report
     * as synced.
     */
    public void updateSyncStatus(
            long reportId,
            @NonNull ReportSyncStatus status,
            @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> {
            int rows = reportDao.updateSyncStatus(reportId, status.name());
            return rows > 0
                    ? OperationResult.success(rows)
                    : OperationResult.failure("The report no longer exists.");
        }, callback);
    }

    public void deleteReport(long id, @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> {
            int rows = reportDao.deleteById(id);
            return rows > 0
                    ? OperationResult.success(rows)
                    : OperationResult.failure("The report no longer exists.");
        }, callback);
    }

    private static boolean isValidCoordinatePair(
            @Nullable Double latitude,
            @Nullable Double longitude) {
        if (latitude == null && longitude == null) {
            return true;
        }
        if (latitude == null || longitude == null) {
            return false;
        }
        return latitude >= -90d && latitude <= 90d
                && longitude >= -180d && longitude <= 180d
                && !Double.isNaN(latitude)
                && !Double.isNaN(longitude);
    }

    @Nullable
    private static String cleanImagePath(@Nullable String localImagePath) {
        if (localImagePath == null) {
            return null;
        }
        String trimmed = localImagePath.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static <T> void complete(
            @Nullable RepositoryCallback<T> callback,
            OperationResult<T> result) {
        if (callback != null) {
            callback.onResult(result);
        }
    }
}
