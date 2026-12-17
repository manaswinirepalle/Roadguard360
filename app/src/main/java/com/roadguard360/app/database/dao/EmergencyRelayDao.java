package com.roadguard360.app.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.roadguard360.app.database.entity.EmergencyRelayEvent;

import java.util.List;

@Dao
public interface EmergencyRelayDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(EmergencyRelayEvent event);

    @Query("SELECT * FROM emergency_relay_events ORDER BY createdAtMs DESC")
    LiveData<List<EmergencyRelayEvent>> observeAll();

    @Query("SELECT * FROM emergency_relay_events WHERE eventId = :eventId LIMIT 1")
    EmergencyRelayEvent findByEventId(String eventId);

    @Query("UPDATE emergency_relay_events SET status = :status, hopCount = :hopCount, relayAttempts = :relayAttempts, lastRelayAttemptMs = :lastRelayAttemptMs, acknowledged = :acknowledged, messagePayloadJson = :messagePayloadJson WHERE eventId = :eventId")
    int updateStatus(String eventId, String status, int hopCount, int relayAttempts,
                     long lastRelayAttemptMs, boolean acknowledged, String messagePayloadJson);

    @Query("UPDATE emergency_relay_events SET status = :status WHERE eventId = :eventId")
    int updateStatusOnly(String eventId, String status);

    @Query("UPDATE emergency_relay_events SET status = 'PENDING_ACK', hopCount = :hopCount, relayAttempts = relayAttempts + 1, lastRelayAttemptMs = :attemptMs, acknowledged = 0 WHERE eventId = :eventId")
    int recordDeliveryAttempt(String eventId, int hopCount, long attemptMs);

    @Query("UPDATE emergency_relay_events SET status = 'ACKNOWLEDGED', acknowledged = 1, acknowledgedByDeviceId = :recipientDeviceId WHERE eventId = :eventId")
    int markAcknowledged(String eventId, String recipientDeviceId);

    @Query("SELECT * FROM emergency_relay_events WHERE status = 'PENDING_ACK' AND acknowledged = 0 AND expiresAtMs > :nowMs AND messagePayloadJson IS NOT NULL ORDER BY lastRelayAttemptMs DESC, createdAtMs DESC LIMIT 1")
    EmergencyRelayEvent getLatestPendingLocalNow(long nowMs);

    @Query("SELECT * FROM emergency_relay_events WHERE status NOT IN ('EXPIRED') AND expiresAtMs < :nowMs")
    List<EmergencyRelayEvent> findExpired(long nowMs);

    @Query("UPDATE emergency_relay_events SET status = 'EXPIRED' WHERE expiresAtMs < :nowMs AND status != 'EXPIRED'")
    int markExpired(long nowMs);
}