package com.roadguard360.app.services;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/**
 * Single source of truth for internet reachability.
 *
 * <p>A network link alone is not treated as internet access. The state is only
 * {@link State#ONLINE} when the active network reports both the INTERNET and
 * VALIDATED capabilities. The monitor never performs a request itself, so it is
 * safe to observe while offline.</p>
 */
public final class ConnectivityMonitor {

    public enum State {
        /** No reliable answer yet, or the platform refused the capability query. */
        UNKNOWN,
        /** An active network has validated internet access. */
        ONLINE,
        /** A network is connected but internet access is not validated. */
        LIMITED,
        /** No active network at all. */
        OFFLINE
    }

    private final ConnectivityManager connectivityManager;
    private final MutableLiveData<State> state =
            new MutableLiveData<>(State.UNKNOWN);

    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean callbackRegistered;

    public ConnectivityMonitor(Context context) {
        Context appContext = context.getApplicationContext();
        connectivityManager =
                (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        state.setValue(readState());
        registerCallback();
    }

    public LiveData<State> state() {
        return state;
    }

    public State currentState() {
        State value = state.getValue();
        return value == null ? State.UNKNOWN : value;
    }

    /**
     * Reads the live capability state. This is a cheap platform query and is
     * used for the initial value; later changes arrive through the callback.
     */
    public State readState() {
        if (connectivityManager == null) {
            return State.UNKNOWN;
        }
        try {
            Network activeNetwork = connectivityManager.getActiveNetwork();
            if (activeNetwork == null) {
                return State.OFFLINE;
            }
            NetworkCapabilities capabilities =
                    connectivityManager.getNetworkCapabilities(activeNetwork);
            if (capabilities == null) {
                return State.LIMITED;
            }
            return fromCapabilities(
                    true,
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        } catch (SecurityException exception) {
            return State.UNKNOWN;
        }
    }

    /**
     * Maps platform capability facts to a user-facing state. Kept pure for
     * unit tests: a connected network without validated internet is LIMITED,
     * not ONLINE.
     */
    public static State fromCapabilities(
            boolean hasActiveNetwork,
            boolean hasInternetCapability,
            boolean isValidated) {
        if (!hasActiveNetwork) {
            return State.OFFLINE;
        }
        if (hasInternetCapability && isValidated) {
            return State.ONLINE;
        }
        return State.LIMITED;
    }

    private void registerCallback() {
        if (callbackRegistered || connectivityManager == null) {
            return;
        }
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                publishCurrentState();
            }

            @Override
            public void onLost(@NonNull Network network) {
                publishCurrentState();
            }

            @Override
            public void onCapabilitiesChanged(
                    @NonNull Network network,
                    @NonNull NetworkCapabilities capabilities) {
                publishCurrentState();
            }

            @Override
            public void onUnavailable() {
                publishCurrentState();
            }
        };
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback);
            callbackRegistered = true;
        } catch (SecurityException | IllegalStateException exception) {
            // The initial state stays visible; the app still works offline.
            networkCallback = null;
        }
    }

    private void publishCurrentState() {
        state.postValue(readState());
    }

    /**
     * Removes the platform callback. The monitor is application-scoped, so this
     * is only needed by tests or by a future process-wide shutdown path.
     */
    public synchronized void close() {
        if (callbackRegistered && networkCallback != null && connectivityManager != null) {
            try {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            } catch (IllegalArgumentException ignored) {
                // Already unregistered.
            }
        }
        callbackRegistered = false;
        networkCallback = null;
    }
}
