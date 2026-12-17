package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Locally stored SOS relay event. Stores only relay-needed metadata.
 * No emergency contacts, no phone numbers, no auth secrets.
 */
@Entity(
        tableName = "emergency_relay_events",
        indices = {
                @Index(value = {"eventId"}, unique = true),
                @Index(value = {"createdAtMs"})
        })
public class EmergencyRelayEvent {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String eventId;

    public long createdAtMs;
    public long expiresAtMs;

    /** CREATED, PENDING_ACK, RECEIVED, ACKNOWLEDGED, EXPIRED, DELIVERY_UNCONFIRMED */
    @NonNull
    public String status;

    public int hopCount;
    public int relayAttempts;
    public long lastRelayAttemptMs;
    public boolean acknowledged;

    /** HIGH/MEDIUM/LOW - user-selected/local default. */
    @NonNull
    public String severity;

    public boolean hasLocation;
    public Double latitude;
    public Double longitude;
    public long locationTimestampMs;

    /** Optional short description. */
    public String description;

    /** true when this phone created the SOS; false when received from relay. */
    public boolean originatedLocally;

    @NonNull
    @ColumnInfo(defaultValue = "''")
    public String senderDeviceId = "";

    @Nullable
    public String acknowledgedByDeviceId;

    @Nullable
    public String messagePayloadJson;
}