package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.ReportSource;
import com.roadguard360.app.models.VerificationStatus;

/**
 * A road hazard kept on the phone so it stays visible after the app is closed
 * or the connection drops. Module 02 does not download or upload hazards.
 */
@Entity(
        tableName = "saved_hazards",
        indices = {
                @Index("hazardType"),
                @Index("reportedAt"),
                @Index(value = {"latitude", "longitude"})
        })
public class SavedHazard {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String hazardType = HazardCategory.OTHER.name();

    public double latitude;

    public double longitude;

    @NonNull
    public String description = "";

    /** Epoch millis supplied by the reporting code. */
    public long reportedAt;

    public long lastUpdatedAt;

    @NonNull
    public String verificationStatus = VerificationStatus.UNVERIFIED.name();

    @NonNull
    public String source = ReportSource.RIDER_REPORT.name();

    @NonNull
    public static SavedHazard create(
            @NonNull HazardCategory category,
            double latitude,
            double longitude,
            @NonNull String description,
            long reportedAt) {
        SavedHazard hazard = new SavedHazard();
        hazard.hazardType = category.name();
        hazard.latitude = latitude;
        hazard.longitude = longitude;
        hazard.description = description;
        hazard.reportedAt = reportedAt;
        hazard.lastUpdatedAt = reportedAt;
        hazard.verificationStatus = VerificationStatus.UNVERIFIED.name();
        hazard.source = ReportSource.RIDER_REPORT.name();
        return hazard;
    }
}
