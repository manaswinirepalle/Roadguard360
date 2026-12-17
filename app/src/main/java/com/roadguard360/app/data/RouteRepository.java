package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.RouteDao;
import com.roadguard360.app.database.entity.OfflineRoute;
import com.roadguard360.app.models.OperationResult;

import java.util.List;
import java.util.concurrent.Executor;

/**
 * Stores route metadata for the future offline navigation module. This class
 * does not download maps and makes no claim that a route can be navigated.
 */
public final class RouteRepository extends LocalRepository {

    private final RouteDao routeDao;

    public RouteRepository(
            AppDatabase database,
            Executor databaseExecutor,
            Handler mainHandler) {
        super(databaseExecutor, mainHandler);
        routeDao = database.routeDao();
    }

    public LiveData<List<OfflineRoute>> observeRoutes() {
        return routeDao.observeAll();
    }

    public LiveData<Integer> observeAvailableRouteCount() {
        return routeDao.observeAvailableCount();
    }

    public void saveRoute(
            @NonNull String routeName,
            double startLatitude,
            double startLongitude,
            double destinationLatitude,
            double destinationLongitude,
            @Nullable RepositoryCallback<Long> callback) {
        String cleanName = routeName.trim();
        if (cleanName.isEmpty()) {
            complete(callback, OperationResult.failure("A route name is required."));
            return;
        }
        if (!isValidCoordinate(startLatitude, startLongitude)
                || !isValidCoordinate(destinationLatitude, destinationLongitude)) {
            complete(callback, OperationResult.failure("Coordinates are outside the valid range."));
            return;
        }

        long now = System.currentTimeMillis();
        OfflineRoute route = OfflineRoute.create(
                cleanName,
                startLatitude,
                startLongitude,
                destinationLatitude,
                destinationLongitude,
                now);
        runOperation(() -> {
            long id = routeDao.insert(route);
            return OperationResult.success(id);
        }, callback);
    }

    public void setAvailableOffline(
            long routeId,
            boolean available,
            @Nullable RepositoryCallback<Integer> callback) {
        long now = System.currentTimeMillis();
        runOperation(() -> {
            int rows = routeDao.setAvailableOffline(routeId, available, now);
            return rows > 0
                    ? OperationResult.success(rows)
                    : OperationResult.failure("The route no longer exists.");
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
