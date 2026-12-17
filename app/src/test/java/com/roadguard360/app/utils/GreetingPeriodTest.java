package com.roadguard360.app.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class GreetingPeriodTest {

    @Test
    public void morningStartsAtFive() {
        assertEquals(GreetingPeriod.MORNING, GreetingPeriod.forHour(5));
        assertEquals(GreetingPeriod.MORNING, GreetingPeriod.forHour(11));
    }

    @Test
    public void afternoonCoversMiddayToLateAfternoon() {
        assertEquals(GreetingPeriod.AFTERNOON, GreetingPeriod.forHour(12));
        assertEquals(GreetingPeriod.AFTERNOON, GreetingPeriod.forHour(16));
    }

    @Test
    public void eveningCoversLateAfternoonToNight() {
        assertEquals(GreetingPeriod.EVENING, GreetingPeriod.forHour(17));
        assertEquals(GreetingPeriod.EVENING, GreetingPeriod.forHour(20));
    }

    @Test
    public void nightCoversLateNightAndEarlyMorning() {
        assertEquals(GreetingPeriod.NIGHT, GreetingPeriod.forHour(21));
        assertEquals(GreetingPeriod.NIGHT, GreetingPeriod.forHour(23));
        assertEquals(GreetingPeriod.NIGHT, GreetingPeriod.forHour(0));
        assertEquals(GreetingPeriod.NIGHT, GreetingPeriod.forHour(4));
    }

    @Test
    public void rejectsInvalidHours() {
        assertThrows(IllegalArgumentException.class,
                () -> GreetingPeriod.forHour(-1));
        assertThrows(IllegalArgumentException.class,
                () -> GreetingPeriod.forHour(24));
    }
}
