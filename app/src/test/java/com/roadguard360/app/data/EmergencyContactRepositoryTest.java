package com.roadguard360.app.data;

import static org.junit.Assert.*;

import org.junit.Test;

public class EmergencyContactRepositoryTest {

    @Test
    public void normalizePhone_keepsLeadingPlusAndDigits() {
        assertEquals("+911234567890", EmergencyContactRepository.normalizePhone(" +91 123-456-7890 "));
        assertEquals("112", EmergencyContactRepository.normalizePhone("112"));
    }

    @Test
    public void isValidPhone_acceptsCommonFormats_rejectsBadInput() {
        assertTrue(EmergencyContactRepository.isValidPhone("+1 555-123-4567"));
        assertTrue(EmergencyContactRepository.isValidPhone("9876543210"));
        assertFalse(EmergencyContactRepository.isValidPhone("12"));
        assertFalse(EmergencyContactRepository.isValidPhone("abc-def"));
        assertFalse(EmergencyContactRepository.isValidPhone(""));
        assertFalse(EmergencyContactRepository.isValidPhone(null));
    }
}
