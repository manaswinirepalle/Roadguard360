package com.roadguard360.app.models;

public final class OfflinePackStatus {

    public enum State {
        READY,
        INCOMPLETE,
        UNAVAILABLE
    }

    private final State state;
    private final int contactCount;

    private OfflinePackStatus(State state, int contactCount) {
        this.state = state;
        this.contactCount = contactCount;
    }

    public static OfflinePackStatus ready(int contactCount) {
        return new OfflinePackStatus(State.READY, contactCount);
    }

    public static OfflinePackStatus incomplete() {
        return new OfflinePackStatus(State.INCOMPLETE, 0);
    }

    public static OfflinePackStatus unavailable() {
        return new OfflinePackStatus(State.UNAVAILABLE, 0);
    }

    public State state() {
        return state;
    }

    public int contactCount() {
        return contactCount;
    }
}
