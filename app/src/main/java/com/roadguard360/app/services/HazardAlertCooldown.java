package com.roadguard360.app.services;

import androidx.annotation.NonNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-hazard warning memory. A rider hears about a hazard once on entry, then
 * only after moving away and back or after a long cooldown with meaningful
 * additional approach. This prevents a stationary rider from being warned
 * repeatedly about the same saved record.
 */
public final class HazardAlertCooldown {

    public static final long COOLDOWN_MS = 30_000L;
    public static final float REENTER_MARGIN_M = 50f;
    public static final float CLOSER_BY_M = 25f;

    private final Map<Long, HazardState> states = new HashMap<>();

    private static final class HazardState {
        float lastAlertDistanceM;
        long lastAlertAtMs;
        boolean inside;

        HazardState(float distanceM, long nowMs) {
            lastAlertDistanceM = distanceM;
            lastAlertAtMs = nowMs;
            inside = true;
        }
    }

    /**
     * Call for every valid saved hazard, including those outside the radius, so
     * the tracker can forget a previous approach when the rider moves away.
     *
     * @return true only when this hazard should produce a fresh warning now.
     */
    public boolean check(long hazardId, float distanceM, int radiusM, long nowMs) {
        if (distanceM < 0f || Float.isNaN(distanceM) || Float.isInfinite(distanceM)) {
            return false;
        }

        HazardState state = states.get(hazardId);
        if (distanceM > radiusM + REENTER_MARGIN_M) {
            if (state != null) {
                state.inside = false;
                state.lastAlertDistanceM = distanceM;
            }
            return false;
        }
        if (distanceM > radiusM) {
            if (state != null) {
                state.inside = false;
            }
            return false;
        }

        if (state == null || !state.inside) {
            states.put(hazardId, new HazardState(distanceM, nowMs));
            return true;
        }

        boolean cooledDown = nowMs - state.lastAlertAtMs >= COOLDOWN_MS;
        boolean meaningfullyCloser =
                distanceM <= state.lastAlertDistanceM - CLOSER_BY_M;
        if (cooledDown && meaningfullyCloser) {
            state.lastAlertDistanceM = distanceM;
            state.lastAlertAtMs = nowMs;
            return true;
        }
        return false;
    }

    public void clear() {
        states.clear();
    }

    public int trackedCount() {
        return states.size();
    }

    /** Removes records no longer present in the local hazard list. */
    public void retainAll(@NonNull Iterable<Long> hazardIds) {
        Map<Long, HazardState> retained = new HashMap<>();
        for (Long id : hazardIds) {
            if (id != null && states.containsKey(id)) {
                retained.put(id, states.get(id));
            }
        }
        states.clear();
        states.putAll(retained);
    }
}
