package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.roadguard360.app.database.entity.OfflineRoute;

import java.util.List;

@Dao
public interface RouteDao {

    @Insert
    long insert(OfflineRoute route);

    @Update
    int update(OfflineRoute route);

    @Query("SELECT * FROM offline_routes ORDER BY lastUpdatedAt DESC")
    LiveData<List<OfflineRoute>> observeAll();

    @Query("SELECT COUNT(*) FROM offline_routes WHERE isAvailableOffline = 1")
    LiveData<Integer> observeAvailableCount();

    @Query("SELECT COUNT(*) FROM offline_routes")
    int countNow();

    @Query("SELECT COUNT(*) FROM offline_routes WHERE isAvailableOffline = 1")
    int availableCountNow();

    @Query("SELECT MAX(lastUpdatedAt) FROM offline_routes")
    Long maxLastUpdatedAt();

    @Query("UPDATE offline_routes SET isAvailableOffline = :available, "
            + "lastUpdatedAt = :updatedAt WHERE id = :id")
    int setAvailableOffline(long id, boolean available, long updatedAt);
}
