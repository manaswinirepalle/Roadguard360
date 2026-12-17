package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;

import com.roadguard360.app.database.entity.PendingReport;

import java.util.List;

@Dao
public interface ReportDao {

    @Insert
    long insert(PendingReport report);

    @Update
    int update(PendingReport report);

    @Query("UPDATE pending_reports SET syncStatus = :status WHERE id = :id")
    int updateSyncStatus(long id, String status);

    @Query("SELECT * FROM pending_reports ORDER BY createdAt DESC")
    LiveData<List<PendingReport>> observeAll();

    @Query("SELECT COUNT(*) FROM pending_reports")
    LiveData<Integer> observeCount();

    @Query("SELECT COUNT(*) FROM pending_reports WHERE syncStatus = :status")
    LiveData<Integer> observeCountByStatus(String status);

    @Query("SELECT COUNT(*) FROM pending_reports")
    int countNow();

    @Query("SELECT COUNT(*) FROM pending_reports WHERE syncStatus = :status")
    int countByStatusNow(String status);

    @Query("SELECT MAX(createdAt) FROM pending_reports")
    Long maxCreatedAt();

    /**
     * Used to reject an accidental double tap. An identical category and
     * description inside the window is treated as the same report.
     */
    @Query("SELECT * FROM pending_reports "
            + "WHERE reportType = :reportType AND description = :description "
            + "AND createdAt >= :since ORDER BY createdAt DESC LIMIT 1")
    PendingReport findRecentDuplicate(String reportType, String description, long since);

    @Query("DELETE FROM pending_reports WHERE id = :id")
    int deleteById(long id);
}
