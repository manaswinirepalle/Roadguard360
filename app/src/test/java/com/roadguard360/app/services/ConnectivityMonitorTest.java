package com.roadguard360.app.services;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ConnectivityMonitorTest {

    @Test
    public void noActiveNetwork_isOffline() {
        assertEquals(
                ConnectivityMonitor.State.OFFLINE,
                ConnectivityMonitor.fromCapabilities(false, false, false));
    }

    @Test
    public void validatedInternet_isOnline() {
        assertEquals(
                ConnectivityMonitor.State.ONLINE,
                ConnectivityMonitor.fromCapabilities(true, true, true));
    }

    @Test
    public void connectedButNotValidated_isLimited() {
        assertEquals(
                ConnectivityMonitor.State.LIMITED,
                ConnectivityMonitor.fromCapabilities(true, true, false));
    }

    @Test
    public void connectedWithoutInternetCapability_isLimited() {
        assertEquals(
                ConnectivityMonitor.State.LIMITED,
                ConnectivityMonitor.fromCapabilities(true, false, false));
    }

    @Test
    public void validatedFlagWithoutInternetCapability_isLimited() {
        // Defensive: both signals are required before claiming internet access.
        assertEquals(
                ConnectivityMonitor.State.LIMITED,
                ConnectivityMonitor.fromCapabilities(true, false, true));
    }
}
