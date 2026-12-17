package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.roadguard360.app.database.entity.CrashEvent;

import java.util.List;

@Dao
public interface CrashEventDao {
    @Insert
    long insert(CrashEvent event);

    @Update
    int update(CrashEvent event);

    @Query("SELECT * FROM crash_events ORDER BY createdAt DESC LIMIT 50")
    LiveData<List<CrashEvent>> observeRecent();

    @Query("SELECT * FROM crash_events WHERE id = :id LIMIT 1")
    CrashEvent getById(long id);

    @Query("SELECT * FROM crash_events ORDER BY createdAt DESC LIMIT 1")
    CrashEvent getLatestNow();
}
