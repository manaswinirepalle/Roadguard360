package com.roadguard360.app.services.relay;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;

/**
 * Compact SOS relay payload. Contains only fields needed for relay/awareness.
 * No passwords, no auth secrets, no emergency contacts, no phone numbers.
 */
public final class EmergencyRelayMessage {

    public static final String TYPE_SOS = "SOS";
    public static final int MAX_HOPS = 5;
    public static final long DEFAULT_TTL_MS = 30L * 60L * 1000L; // 30 minutes
    public static final int MAX_DESCRIPTION_LENGTH = 120;
    public static final int MAX_PAYLOAD_BYTES = 2048;

    public final String eventId;
    public final String messageType;
    public final long createdAtMs;
    public final long expiresAtMs;
    public final String senderDeviceId; // anonymous/random per install
    public final String severity; // e.g. HIGH
    @Nullable public final Double latitude;
    @Nullable public final Double longitude;
    public final long locationTimestampMs;
    @Nullable public final String description;
    public final int hopCount;
    public final String integrity; // SHA-256 hex of canonical payload

    public EmergencyRelayMessage(
            @NonNull String eventId,
            @NonNull String messageType,
            long createdAtMs,
            long expiresAtMs,
            @NonNull String senderDeviceId,
            @NonNull String severity,
            @Nullable Double latitude,
            @Nullable Double longitude,
            long locationTimestampMs,
            @Nullable String description,
            int hopCount,
            @NonNull String integrity) {
        this.eventId = eventId;
        this.messageType = messageType;
        this.createdAtMs = createdAtMs;
        this.expiresAtMs = expiresAtMs;
        this.senderDeviceId = senderDeviceId;
        this.severity = severity;
        this.latitude = latitude;
        this.longitude = longitude;
        this.locationTimestampMs = locationTimestampMs;
        this.description = description;
        this.hopCount = hopCount;
        this.integrity = integrity;
    }

    public static EmergencyRelayMessage createNew(
            @NonNull String senderDeviceId,
            @NonNull String severity,
            @Nullable Double latitude,
            @Nullable Double longitude,
            long locationTimestampMs,
            @Nullable String description,
            long nowMs) {
        String eventId = UUID.randomUUID().toString();
        String cleanDesc = sanitizeDescription(description);
        long expires = nowMs + DEFAULT_TTL_MS;
        String integrity = RelayPayloadProtector.sha256Hex(canonical(eventId, TYPE_SOS, nowMs, expires,
                senderDeviceId, severity, latitude, longitude, locationTimestampMs, cleanDesc, 0));
        return new EmergencyRelayMessage(eventId, TYPE_SOS, nowMs, expires, senderDeviceId,
                severity, latitude, longitude, locationTimestampMs, cleanDesc, 0, integrity);
    }

    public EmergencyRelayMessage forwardedCopy() {
        int nextHop = hopCount + 1;
        String integrity2 = RelayPayloadProtector.sha256Hex(canonical(eventId, messageType, createdAtMs, expiresAtMs,
                senderDeviceId, severity, latitude, longitude, locationTimestampMs, description, nextHop));
        return new EmergencyRelayMessage(eventId, messageType, createdAtMs, expiresAtMs,
                senderDeviceId, severity, latitude, longitude, locationTimestampMs, description, nextHop, integrity2);
    }

    public boolean isExpired(long nowMs) {
        return nowMs > expiresAtMs || expiresAtMs <= 0 || createdAtMs <= 0 || expiresAtMs < createdAtMs;
    }

    public boolean canForward(long nowMs) {
        return !isExpired(nowMs) && hopCount >= 0 && hopCount < MAX_HOPS && isValidForProcessing(nowMs);
    }

    public boolean isValidForProcessing(long nowMs) {
        if (!isUuid(eventId) || !isUuid(senderDeviceId)) return false;
        if (!TYPE_SOS.equals(messageType)) return false;
        if (createdAtMs <= 0 || expiresAtMs <= createdAtMs) return false;
        if (isExpired(nowMs)) return false;
        if (hopCount < 0 || hopCount > MAX_HOPS) return false;
        if (severity == null || severity.trim().isEmpty() || severity.length() > 20) return false;
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) return false;
        if (!validCoordinatePair(latitude, longitude)) return false;
        if (locationTimestampMs < 0) return false;
        if (integrity == null || !integrity.matches("[0-9a-f]{64}")) return false;
        String expected = RelayPayloadProtector.sha256Hex(canonical(eventId, messageType, createdAtMs, expiresAtMs,
                senderDeviceId, severity, latitude, longitude, locationTimestampMs, description, hopCount));
        return expected.equals(integrity);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("eventId", eventId);
        o.put("messageType", messageType);
        o.put("createdAtMs", createdAtMs);
        o.put("expiresAtMs", expiresAtMs);
        o.put("senderDeviceId", senderDeviceId);
        o.put("severity", severity);
        if (latitude != null) o.put("latitude", latitude);
        if (longitude != null) o.put("longitude", longitude);
        o.put("locationTimestampMs", locationTimestampMs);
        if (description != null) o.put("description", description);
        o.put("hopCount", hopCount);
        o.put("integrity", integrity);
        return o;
    }

    public String toJsonSafe() {
        try { return toJson().toString(); } catch (Exception e) { return "{}"; }
    }

    @Nullable
    public static EmergencyRelayMessage fromJsonString(@NonNull String json, long nowMs) {
        if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_PAYLOAD_BYTES) return null;
        try {
            JSONObject o = new JSONObject(json);
            String eventId = o.optString("eventId", "");
            String messageType = o.optString("messageType", "");
            long createdAtMs = o.optLong("createdAtMs", -1);
            long expiresAtMs = o.optLong("expiresAtMs", -1);
            String senderDeviceId = o.optString("senderDeviceId", "");
            String severity = o.optString("severity", "");
            Double latitude = o.has("latitude") ? o.optDouble("latitude", Double.NaN) : null;
            Double longitude = o.has("longitude") ? o.optDouble("longitude", Double.NaN) : null;
            if (latitude != null && Double.isNaN(latitude)) latitude = null;
            if (longitude != null && Double.isNaN(longitude)) longitude = null;
            long locationTimestampMs = o.optLong("locationTimestampMs", 0);
            String description = o.has("description") ? o.optString("description", null) : null;
            int hopCount = o.optInt("hopCount", -1);
            String integrity = o.optString("integrity", "");
            EmergencyRelayMessage msg = new EmergencyRelayMessage(eventId, messageType, createdAtMs, expiresAtMs,
                    senderDeviceId, severity, latitude, longitude, locationTimestampMs,
                    sanitizeDescription(description), hopCount, integrity.toLowerCase(Locale.US));
            return msg.isValidForProcessing(nowMs) ? msg : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String canonical(String eventId, String messageType, long createdAtMs, long expiresAtMs,
                                   String senderDeviceId, String severity,
                                   @Nullable Double latitude, @Nullable Double longitude,
                                   long locationTimestampMs, @Nullable String description, int hopCount) {
        return "v1|" + eventId + "|" + messageType + "|" + createdAtMs + "|" + expiresAtMs + "|"
                + senderDeviceId + "|" + severity + "|"
                + (latitude == null ? "" : String.valueOf(latitude)) + "|"
                + (longitude == null ? "" : String.valueOf(longitude)) + "|"
                + locationTimestampMs + "|" + (description == null ? "" : description) + "|" + hopCount;
    }

    private static boolean validCoordinatePair(@Nullable Double lat, @Nullable Double lon) {
        if (lat == null && lon == null) return true;
        if (lat == null || lon == null) return false;
        if (Double.isNaN(lat) || Double.isInfinite(lat) || Double.isNaN(lon) || Double.isInfinite(lon)) return false;
        return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180;
    }

    private static boolean isUuid(String value) {
        if (value == null) return false;
        try { UUID.fromString(value); return true; } catch (Exception e) { return false; }
    }

    @Nullable
    private static String sanitizeDescription(@Nullable String description) {
        if (description == null) return null;
        String trimmed = description.trim();
        if (trimmed.isEmpty()) return null;
        if (trimmed.length() > MAX_DESCRIPTION_LENGTH) trimmed = trimmed.substring(0, MAX_DESCRIPTION_LENGTH);
        return trimmed;
    }
}