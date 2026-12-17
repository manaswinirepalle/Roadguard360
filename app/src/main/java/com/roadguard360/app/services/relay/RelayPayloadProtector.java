package com.roadguard360.app.services.relay;

import androidx.annotation.NonNull;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Integrity protection for relay payloads.
 *
 * <p>Current implementation uses SHA-256 over a canonical payload to detect
 * accidental corruption or silent alteration. It does NOT authenticate the
 * sender because no shared secret/key management is implemented in this module.
 * A future version can replace this with HMAC/signature using managed keys.</p>
 */
public final class RelayPayloadProtector {

    private RelayPayloadProtector() {
    }

    @NonNull
    public static String sha256Hex(@NonNull String canonicalPayload) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(canonicalPayload.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            // SHA-256 is required on Android/JDK; fallback should never happen.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}