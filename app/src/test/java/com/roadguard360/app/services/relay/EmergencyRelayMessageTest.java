package com.roadguard360.app.services.relay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmergencyRelayMessageTest {

    @Test
    public void createNew_buildsValidMessage() {
        long now = 1_700_000_000_000L;
        EmergencyRelayMessage msg = EmergencyRelayMessage.createNew(
                "11111111-1111-1111-1111-111111111111", "HIGH",
                12.34, 56.78, now, "Need help", now);
        assertNotNull(msg);
        assertTrue(msg.isValidForProcessing(now));
        assertEquals(0, msg.hopCount);
        assertEquals("SOS", msg.messageType);
        assertTrue(msg.canForward(now));
    }

    @Test
    public void forwardedCopy_incrementsHopAndKeepsIntegrityValid() {
        long now = 1_700_000_000_000L;
        EmergencyRelayMessage msg = EmergencyRelayMessage.createNew(
                "11111111-1111-1111-1111-111111111111", "HIGH", null, null, 0L, null, now);
        EmergencyRelayMessage fwd = msg.forwardedCopy();
        assertEquals(1, fwd.hopCount);
        assertTrue(fwd.isValidForProcessing(now));
        assertEquals(msg.eventId, fwd.eventId);
    }

    @Test
    public void invalidOrTamperedMessage_isRejected() {
        long now = 1_700_000_000_000L;
        EmergencyRelayMessage msg = EmergencyRelayMessage.createNew(
                "11111111-1111-1111-1111-111111111111", "HIGH", null, null, 0L, null, now);
        String tampered = msg.toJsonSafe().replace("\"hopCount\":0", "\"hopCount\":1");
        assertNull(EmergencyRelayMessage.fromJsonString(tampered, now));
    }

    @Test
    public void expiredOrHopLimit_cannotForward() {
        long now = 1_700_000_000_000L;
        EmergencyRelayMessage msg = EmergencyRelayMessage.createNew(
                "11111111-1111-1111-1111-111111111111", "HIGH", null, null, 0L, null, now);
        assertFalse(msg.canForward(now + EmergencyRelayMessage.DEFAULT_TTL_MS + 1));
        EmergencyRelayMessage capped = new EmergencyRelayMessage(msg.eventId, msg.messageType, msg.createdAtMs, msg.expiresAtMs,
                msg.senderDeviceId, msg.severity, msg.latitude, msg.longitude, msg.locationTimestampMs, msg.description,
                EmergencyRelayMessage.MAX_HOPS,
                RelayPayloadProtector.sha256Hex(EmergencyRelayMessage.canonical(msg.eventId, msg.messageType, msg.createdAtMs, msg.expiresAtMs,
                        msg.senderDeviceId, msg.severity, msg.latitude, msg.longitude, msg.locationTimestampMs, msg.description, EmergencyRelayMessage.MAX_HOPS)));
        assertTrue(capped.isValidForProcessing(now));
        assertFalse(capped.canForward(now));
    }
}
