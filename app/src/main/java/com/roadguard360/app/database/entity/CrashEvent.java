package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Local record of a crash-detection/SOS workflow outcome. No personal data beyond optional lat/lon. */
@Entity(tableName = "crash_events", indices = {@Index(value = {"createdAt"}, unique = false)})
public class CrashEvent {
    public static final String OUTCOME_DETECTED = "DETECTED";
    public static final String OUTCOME_PENDING = "PENDING";
    public static final String OUTCOME_CANCELLED_SAFE = "CANCELLED_SAFE";
    public static final String OUTCOME_COUNTDOWN_EXPIRED = "COUNTDOWN_EXPIRED";
    public static final String OUTCOME_SOS_SMS_OPENED = "SOS_SMS_OPENED";
    public static final String OUTCOME_CALL_OPENED = "CALL_OPENED";
    public static final String OUTCOME_FAILED = "FAILED";

    @PrimaryKey(autoGenerate = true)
    public long id;
    public long createdAt;
    /** See OUTCOME_* constants. */
    @NonNull public String outcome = OUTCOME_DETECTED;
    public float peakAccelerationMps2;
    public float peakRotationRadPerSec;
    public Double latitude;
    public Double longitude;
    public long locationTimestampMs;
    public boolean usedLastKnownLocation;
    @NonNull public String note = "";

    public static CrashEvent detected(long createdAt, float peakAcc, float peakRot) {
        CrashEvent e = new CrashEvent();
        e.createdAt = createdAt;
        e.outcome = OUTCOME_DETECTED;
        e.peakAccelerationMps2 = peakAcc;
        e.peakRotationRadPerSec = peakRot;
        return e;
    }
}
