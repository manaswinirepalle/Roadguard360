package com.roadguard360.app.models;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;

import com.roadguard360.app.R;

/**
 * Local lifecycle of a report. Module 02 only ever creates PENDING records;
 * the other values exist so a later synchronization module can update them
 * without changing the schema.
 */
public enum ReportSyncStatus {

    PENDING(R.string.sync_status_pending),
    SYNCED(R.string.sync_status_synced),
    FAILED(R.string.sync_status_failed),
    UNKNOWN(R.string.sync_status_unknown);

    @StringRes
    private final int labelRes;

    ReportSyncStatus(@StringRes int labelRes) {
        this.labelRes = labelRes;
    }

    @StringRes
    public int labelRes() {
        return labelRes;
    }

    @NonNull
    public static ReportSyncStatus fromStored(String value) {
        if (value != null) {
            for (ReportSyncStatus status : values()) {
                if (status.name().equals(value)) {
                    return status;
                }
            }
        }
        return UNKNOWN;
    }
}
