package com.roadguard360.app.database.dao;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.roadguard360.app.database.entity.EmergencyContact;

import java.util.List;

@Dao
public interface EmergencyContactDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(EmergencyContact contact);

    @Update
    int update(EmergencyContact contact);

    @Query("UPDATE emergency_contacts SET name = CASE WHEN id = :id THEN :name ELSE name END, "
            + "phoneNumber = CASE WHEN id = :id THEN :phone ELSE phoneNumber END, "
            + "relationship = CASE WHEN id = :id THEN :relationship ELSE relationship END, "
            + "isPrimary = CASE WHEN id = :primaryId THEN 1 ELSE 0 END")
    int updateContactAndPrimary(long id, @NonNull String name, @NonNull String phone,
                                @NonNull String relationship, long primaryId);

    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, createdAt ASC, id ASC")
    LiveData<List<EmergencyContact>> observeAll();

    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, createdAt ASC, id ASC")
    List<EmergencyContact> getAllNow();

    @Query("SELECT * FROM emergency_contacts WHERE isPrimary = 1 LIMIT 1")
    EmergencyContact getPrimaryNow();

    @Query("SELECT * FROM emergency_contacts WHERE phoneNumber = :phone LIMIT 1")
    EmergencyContact getByPhoneNow(@NonNull String phone);

    @Query("SELECT * FROM emergency_contacts WHERE id = :id LIMIT 1")
    EmergencyContact getById(long id);

    @Query("DELETE FROM emergency_contacts WHERE id = :id")
    int deleteById(long id);

    @Query("UPDATE emergency_contacts SET isPrimary = CASE WHEN id = :id THEN 1 ELSE 0 END")
    void setPrimaryById(long id);

    @Query("SELECT COUNT(*) FROM emergency_contacts")
    int countNow();
}
