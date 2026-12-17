package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.ReportSyncStatus;

/**
 * A report created on the phone. It is stored immediately, remains PENDING,
 * and is never described as delivered until a real sync module exists.
 *
 * <p>Coordinates and the image path are nullable because a rider may have no
 * location fix or photo when saving. {@code localImagePath} is intended for a
 * file inside app-controlled storage, never an external URI.</p>
 */
@Entity(
        tableName = "pending_reports",
        indices = {
                @Index("syncStatus"),
                @Index("createdAt"),
                @Index(value = {"reportType", "description"})
        })
public class PendingReport {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String reportType = HazardCategory.OTHER.name();

    @NonNull
    public String description = "";

    @Nullable
    public Double latitude;

    @Nullable
    public Double longitude;

    @Nullable
    public String localImagePath;

    public long createdAt;

    @NonNull
    public String syncStatus = ReportSyncStatus.PENDING.name();

    @NonNull
    public static PendingReport create(
            @NonNull HazardCategory category,
            @NonNull String description,
            @Nullable Double latitude,
            @Nullable Double longitude,
            @Nullable String localImagePath,
            long createdAt) {
        PendingReport report = new PendingReport();
        report.reportType = category.name();
        report.description = description;
        report.latitude = latitude;
        report.longitude = longitude;
        report.localImagePath = localImagePath;
        report.createdAt = createdAt;
        report.syncStatus = ReportSyncStatus.PENDING.name();
        return report;
    }
}
