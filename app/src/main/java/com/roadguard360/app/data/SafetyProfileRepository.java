package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.SafetyProfileDao;
import com.roadguard360.app.database.entity.UserSafetyProfile;
import com.roadguard360.app.models.OperationResult;

import java.util.concurrent.Executor;

/**
 * Stores the rider's local safety profile. The emergency contact is private
 * data; callers must not log it or expose it in diagnostics.
 */
public final class SafetyProfileRepository extends LocalRepository {

    private final SafetyProfileDao profileDao;

    public SafetyProfileRepository(
            AppDatabase database,
            Executor databaseExecutor,
            Handler mainHandler) {
        super(databaseExecutor, mainHandler);
        profileDao = database.safetyProfileDao();
    }

    public LiveData<UserSafetyProfile> observeProfile() {
        return profileDao.observe();
    }

    public void saveProfile(
            @NonNull String displayName,
            @NonNull String preferredLanguage,
            @Nullable String emergencyContact,
            @NonNull String emergencyPreferences,
            @Nullable RepositoryCallback<Long> callback) {
        String cleanName = displayName.trim();
        String cleanLanguage = preferredLanguage.trim();
        String cleanPreferences = emergencyPreferences.trim();
        String cleanContact = emergencyContact == null ? null : emergencyContact.trim();
        if (cleanContact != null && cleanContact.isEmpty()) {
            cleanContact = null;
        }
        if (cleanName.isEmpty()) {
            complete(callback, OperationResult.failure("A name is required."));
            return;
        }
        if (cleanLanguage.isEmpty()) {
            cleanLanguage = "en";
        }

        UserSafetyProfile profile = UserSafetyProfile.create(
                cleanName, cleanLanguage, cleanContact, cleanPreferences);
        runOperation(() -> OperationResult.success(profileDao.upsert(profile)), callback);
    }

    public void clearProfile(@Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> OperationResult.success(profileDao.delete()), callback);
    }

    private static <T> void complete(
            @Nullable RepositoryCallback<T> callback,
            OperationResult<T> result) {
        if (callback != null) {
            callback.onResult(result);
        }
    }
}
