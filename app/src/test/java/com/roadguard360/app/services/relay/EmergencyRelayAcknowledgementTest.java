package com.roadguard360.app.services.relay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.UUID;

public class EmergencyRelayAcknowledgementTest {

    @Test
    public void roundTripsValidAcknowledgement() {
        String eventId = UUID.randomUUID().toString();
        String recipientId = UUID.randomUUID().toString();
        EmergencyRelayAcknowledgement ack = new EmergencyRelayAcknowledgement(
                eventId, recipientId, 1_700_000_000_000L);

        EmergencyRelayAcknowledgement parsed =
                EmergencyRelayAcknowledgement.fromPayload(ack.toPayload());

        assertEquals(eventId, parsed.eventId);
        assertEquals(recipientId, parsed.recipientDeviceId);
        assertEquals(1_700_000_000_000L, parsed.acknowledgedAtMs);
    }

    @Test
    public void rejectsMalformedOrOversizedAcknowledgement() {
        assertNull(EmergencyRelayAcknowledgement.fromPayload("{\"type\":\"ACK\"}"));
        StringBuilder oversized = new StringBuilder();
        for (int i = 0; i < 257; i++) oversized.append('x');
        assertNull(EmergencyRelayAcknowledgement.fromPayload(oversized.toString()));
        assertNull(EmergencyRelayAcknowledgement.fromPayload("ACK|bad-id|bad-peer|1"));
    }
}
