package com.roadguard360.app.services.relay;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.UUID;

/** App-level BLE receipt acknowledgement. Peer IDs are not cryptographically authenticated. */
public final class EmergencyRelayAcknowledgement {

    public final String eventId;
    public final String recipientDeviceId;
    public final long acknowledgedAtMs;

    public EmergencyRelayAcknowledgement(@NonNull String eventId,
                                         @NonNull String recipientDeviceId,
                                         long acknowledgedAtMs) {
        this.eventId = eventId;
        this.recipientDeviceId = recipientDeviceId;
        this.acknowledgedAtMs = acknowledgedAtMs;
    }

    @NonNull
    public String toPayload() {
        return "ACK|" + eventId + "|" + recipientDeviceId + "|" + acknowledgedAtMs;
    }

    @Nullable
    public static EmergencyRelayAcknowledgement fromPayload(@NonNull String value) {
        if (value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 256) return null;
        String[] parts = value.split("\\|", -1);
        if (parts.length != 4 || !"ACK".equals(parts[0])
                || !isUuid(parts[1]) || !isUuid(parts[2])) return null;
        try {
            long acknowledgedAt = Long.parseLong(parts[3]);
            if (acknowledgedAt <= 0L) return null;
            return new EmergencyRelayAcknowledgement(parts[1], parts[2], acknowledgedAt);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
