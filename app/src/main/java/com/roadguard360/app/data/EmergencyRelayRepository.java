package com.roadguard360.app.data;

import android.os.Handler;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.EmergencyRelayDao;
import com.roadguard360.app.database.entity.EmergencyRelayEvent;
import com.roadguard360.app.models.OperationResult;
import com.roadguard360.app.services.relay.EmergencyRelayMessage;

import java.util.List;
import java.util.concurrent.Executor;

public final class EmergencyRelayRepository extends LocalRepository {

    private final EmergencyRelayDao dao;

    public EmergencyRelayRepository(AppDatabase database, Executor databaseExecutor, Handler mainHandler) {
        super(databaseExecutor, mainHandler);
        this.dao = database.emergencyRelayDao();
    }

    public LiveData<List<EmergencyRelayEvent>> observeAll() {
        return dao.observeAll();
    }

    public void saveIncoming(EmergencyRelayMessage message, boolean originatedLocally, String status,
                             @Nullable RepositoryCallback<Long> callback) {
        runOperation(() -> {
            EmergencyRelayEvent existing = dao.findByEventId(message.eventId);
            if (existing != null) {
                return OperationResult.duplicate(existing.id);
            }
            EmergencyRelayEvent event = new EmergencyRelayEvent();
            event.eventId = message.eventId;
            event.createdAtMs = message.createdAtMs;
            event.expiresAtMs = message.expiresAtMs;
            event.status = status;
            event.hopCount = message.hopCount;
            event.relayAttempts = 0;
            event.lastRelayAttemptMs = 0L;
            event.acknowledged = false;
            event.severity = message.severity;
            event.hasLocation = message.latitude != null && message.longitude != null;
            event.latitude = message.latitude;
            event.longitude = message.longitude;
            event.locationTimestampMs = message.locationTimestampMs;
            event.description = message.description;
            event.originatedLocally = originatedLocally;
            event.senderDeviceId = message.senderDeviceId;
            event.messagePayloadJson = message.toJsonSafe();
            long id = dao.insert(event);
            if (id == -1) {
                EmergencyRelayEvent after = dao.findByEventId(message.eventId);
                return after == null
                        ? OperationResult.failure("Relay event could not be stored.")
                        : OperationResult.duplicate(after.id);
            }
            return OperationResult.success(id);
        }, callback);
    }

    public void markForwarded(EmergencyRelayMessage forwardedMessage, int relayAttempts, long attemptMs,
                              @Nullable RepositoryCallback<Void> callback) {
        runOperation(() -> {
            dao.updateStatus(forwardedMessage.eventId, "PENDING_ACK", forwardedMessage.hopCount,
                    relayAttempts, attemptMs, false, forwardedMessage.toJsonSafe());
            return OperationResult.success(null);
        }, callback);
    }

    public void recordDeliveryAttempt(String eventId, int hopCount, long attemptMs,
                                     @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> {
            int updated = dao.recordDeliveryAttempt(eventId, hopCount, attemptMs);
            return updated > 0
                    ? OperationResult.success(updated)
                    : OperationResult.failure("Relay event was not found.");
        }, callback);
    }

    public void markAcknowledged(String eventId, String recipientDeviceId,
                                 @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> {
            int updated = dao.markAcknowledged(eventId, recipientDeviceId);
            return updated > 0
                    ? OperationResult.success(updated)
                    : OperationResult.failure("Relay event was not found.");
        }, callback);
    }

    public void loadLatestPendingLocal(long nowMs,
                                       @Nullable RepositoryCallback<EmergencyRelayEvent> callback) {
        runOperation(() -> OperationResult.success(dao.getLatestPendingLocalNow(nowMs)), callback);
    }

    public void markStatus(String eventId, String status, @Nullable RepositoryCallback<Void> callback) {
        runOperation(() -> {
            dao.updateStatusOnly(eventId, status);
            return OperationResult.success(null);
        }, callback);
    }

    public void expireOld(long nowMs, @Nullable RepositoryCallback<Integer> callback) {
        runOperation(() -> OperationResult.success(dao.markExpired(nowMs)), callback);
    }
}