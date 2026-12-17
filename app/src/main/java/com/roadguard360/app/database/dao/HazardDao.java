package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.roadguard360.app.database.entity.SavedHazard;

import java.util.List;

@Dao
public interface HazardDao {

    @Insert
    long insert(SavedHazard hazard);

    @Update
    int update(SavedHazard hazard);

    @Query("SELECT * FROM saved_hazards ORDER BY lastUpdatedAt DESC")
    LiveData<List<SavedHazard>> observeAll();

    @Query("SELECT COUNT(*) FROM saved_hazards")
    LiveData<Integer> observeCount();

    @Query("SELECT COUNT(*) FROM saved_hazards")
    int countNow();

    @Query("SELECT MAX(lastUpdatedAt) FROM saved_hazards")
    Long maxLastUpdatedAt();

    @Query("DELETE FROM saved_hazards WHERE id = :id")
    int deleteById(long id);
}
