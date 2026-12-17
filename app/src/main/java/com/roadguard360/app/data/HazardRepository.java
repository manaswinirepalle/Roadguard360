package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.HazardDao;
import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.OperationResult;
import com.roadguard360.app.models.VerificationStatus;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * Reads and writes hazards stored on this phone. No network or cloud path
 * exists here; a future module decides how to synchronize.
 */
public final class HazardRepository extends LocalRepository {

    private final HazardDao hazardDao;

    public HazardRepository(
            AppDatabase database,
            Executor databaseExecutor,
            Handler mainHandler) {
        super(databaseExecutor, mainHandler);
        hazardDao = database.hazardDao();
    }

    public LiveData<List<SavedHazard>> observeHazards() {
        return hazardDao.observeAll();
    }

    public LiveData<Integer> observeHazardCount() {
        return hazardDao.observeCount();
    }

    public void saveHazard(
            @NonNull HazardCategory category,
            double latitude,
            double longitude,
            @NonNull String description,
            @Nullable RepositoryCallback<Long> callback) {
        String cleanDescription = description.trim();
        if (cleanDescription.isEmpty()) {
            complete(callback, OperationResult.failure("A short description is required."));
            return;
        }
        if (!isValidCoordinate(latitude, longitude)) {
            complete(callback, OperationResult.failure("Coordinates are outside the valid range."));
            return;
        }

        long now = System.currentTimeMillis();
        SavedHazard hazard = SavedHazard.create(
                category, latitude, longitude, cleanDescription, now);
        runOperation(() -> {
            long id = hazardDao.insert(hazard);
            return OperationResult.success(id);
        }, callback);
    }

    public void updateVerificationStatus(
            SavedHazard hazard,
            @NonNull VerificationStatus status,
            @Nullable RepositoryCallback<Integer> callback) {
        hazard.verificationStatus = status.name();
        hazard.lastUpdatedAt = System.currentTimeMillis();
        runOperation(() -> {
            int rows = hazardDao.update(hazard);
            return rows > 0
                    ? OperationResult.success(rows)
                    : OperationResult.failure("The hazard no longer exists.");
        }, callback);
    }

    public void deleteHazard(long id, @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> {
            int rows = hazardDao.deleteById(id);
            return rows > 0
                    ? OperationResult.success(rows)
                    : OperationResult.failure("The hazard no longer exists.");
        }, callback);
    }

    private static boolean isValidCoordinate(double latitude, double longitude) {
        return latitude >= -90d && latitude <= 90d
                && longitude >= -180d && longitude <= 180d
                && !Double.isNaN(latitude)
                && !Double.isNaN(longitude);
    }

    private static <T> void complete(
            @Nullable RepositoryCallback<T> callback,
            OperationResult<T> result) {
        if (callback != null) {
            callback.onResult(result);
        }
    }
}
