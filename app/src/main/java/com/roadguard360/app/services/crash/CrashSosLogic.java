package com.roadguard360.app.services.crash;

/** Small pure helpers for SOS/location decisions (unit-testable). */
public final class CrashSosLogic {
    private CrashSosLogic() {}

    public static boolean isLocationFresh(long locationTimeMs, long nowMs, long maxAgeMs) {
        if (locationTimeMs <= 0 || nowMs <= 0 || maxAgeMs < 0) return false;
        long age = Math.abs(nowMs - locationTimeMs);
        return age <= maxAgeMs;
    }
}
