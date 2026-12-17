package com.roadguard360.app.services;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.roadguard360.app.models.AppMode;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * One app-wide riding session. The mode choice survives a restart; the active
 * session does not, so killing the app always requires a fresh helmet check.
 * No feature owns its own helmet state.
 */
public final class RidingSessionManager {

    private static final String PREFS = "riding_session_preferences";
    private static final String KEY_MODE_CHOSEN = "mode_chosen";
    private static final String KEY_MODE = "mode";

    private final SharedPreferences preferences;
    private final List<OnChangeListener> listeners = new CopyOnWriteArrayList<>();

    private AppMode mode;
    private boolean sessionActive;
    private String verificationNote;
    private long verifiedAtMs;

    public interface OnChangeListener {
        void onRidingSessionChanged();
    }

    public RidingSessionManager(@NonNull Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        mode = parseMode(preferences.getString(KEY_MODE, AppMode.EXPLORE.name()));
        sessionActive = false;
        verificationNote = null;
        verifiedAtMs = 0L;
    }

    public boolean hasChosenMode() {
        return preferences.getBoolean(KEY_MODE_CHOSEN, false);
    }

    @NonNull
    public AppMode mode() {
        return mode;
    }

    public boolean isSessionActive() {
        return sessionActive;
    }

    public boolean isRidingUnlocked() {
        return RidingSessionRules.isRidingUnlocked(mode, sessionActive);
    }

    @Nullable
    public String verificationNote() {
        return verificationNote;
    }

    public long verifiedAtMs() {
        return verifiedAtMs;
    }

    public void chooseRider() {
        setMode(AppMode.RIDER);
    }

    public void chooseExplore() {
        setMode(AppMode.EXPLORE);
    }

    /**
     * Starts the single session after an explicit user confirmation of a real
     * detection result. In-memory-only state is deliberate: process death ends
     * the session and requires a fresh check.
     */
    public void startSession(@NonNull String note) {
        mode = AppMode.RIDER;
        sessionActive = true;
        verificationNote = note;
        verifiedAtMs = System.currentTimeMillis();
        preferences.edit()
                .putBoolean(KEY_MODE_CHOSEN, true)
                .putString(KEY_MODE, mode.name())
                .apply();
        notifyListeners();
    }

    public void endSession() {
        sessionActive = false;
        verificationNote = null;
        verifiedAtMs = 0L;
        notifyListeners();
    }

    public void addListener(@NonNull OnChangeListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(@NonNull OnChangeListener listener) {
        listeners.remove(listener);
    }

    private void setMode(@NonNull AppMode newMode) {
        mode = newMode;
        sessionActive = false;
        verificationNote = null;
        verifiedAtMs = 0L;
        preferences.edit()
                .putBoolean(KEY_MODE_CHOSEN, true)
                .putString(KEY_MODE, mode.name())
                .apply();
        notifyListeners();
    }

    private void notifyListeners() {
        for (OnChangeListener listener : listeners) {
            listener.onRidingSessionChanged();
        }
    }

    @NonNull
    private static AppMode parseMode(@Nullable String stored) {
        if (stored == null) {
            return AppMode.EXPLORE;
        }
        try {
            return AppMode.valueOf(stored);
        } catch (IllegalArgumentException ignored) {
            return AppMode.EXPLORE;
        }
    }
}
