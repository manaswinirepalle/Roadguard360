package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.Nullable;

import com.roadguard360.app.models.OperationResult;

import java.util.concurrent.Callable;
import java.util.concurrent.Executor;

/**
 * Shared plumbing for the local repositories: every write runs on the app's
 * single background executor, exceptions are converted into a failure result,
 * and callbacks return on the main thread. Screens never touch Room directly.
 */
abstract class LocalRepository {

    private static final String STORAGE_ERROR = "Local storage is unavailable.";

    private final Executor databaseExecutor;
    private final Handler mainHandler;

    LocalRepository(Executor databaseExecutor, Handler mainHandler) {
        this.databaseExecutor = databaseExecutor;
        this.mainHandler = mainHandler;
    }

    protected final <T> void runOperation(
            Callable<OperationResult<T>> work,
            @Nullable RepositoryCallback<T> callback) {
        databaseExecutor.execute(() -> {
            OperationResult<T> result;
            try {
                result = work.call();
            } catch (Exception exception) {
                // Deliberately generic: exception text may contain database details.
                result = OperationResult.failure(STORAGE_ERROR);
            }
            if (callback != null) {
                OperationResult<T> finalResult = result;
                mainHandler.post(() -> callback.onResult(finalResult));
            }
        });
    }
}
