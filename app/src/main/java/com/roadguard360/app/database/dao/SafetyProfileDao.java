package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.roadguard360.app.database.entity.UserSafetyProfile;

@Dao
public interface SafetyProfileDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long upsert(UserSafetyProfile profile);

    @Query("SELECT * FROM user_safety_profile WHERE id = 1")
    LiveData<UserSafetyProfile> observe();

    @Query("SELECT * FROM user_safety_profile WHERE id = 1")
    UserSafetyProfile getNow();

    @Query("SELECT COUNT(*) FROM user_safety_profile")
    int countNow();

    @Query("DELETE FROM user_safety_profile WHERE id = 1")
    int delete();
}
