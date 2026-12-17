package com.roadguard360.app.services.relay;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.util.Log;
import android.annotation.SuppressLint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.roadguard360.app.data.EmergencyRelayRepository;
import com.roadguard360.app.database.entity.EmergencyRelayEvent;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Best-effort nearby emergency relay using BLE discovery + GATT message read.
 *
 * <p>Honest limitations: requires nearby participating device, Bluetooth on,
 * permissions granted, compatible Android BLE behavior. BLE range is limited and
 * delivery is not guaranteed. This does not contact emergency services.</p>
 */
public final class EmergencyRelayManager {

    public static final ParcelUuid RELAY_SERVICE_UUID = ParcelUuid.fromString("2f6a8b30-7b6a-4d65-9d7f-9f2e1f0b3601");
    public static final UUID SERVICE_UUID = UUID.fromString("2f6a8b30-7b6a-4d65-9d7f-9f2e1f0b3601");
    public static final UUID MESSAGE_CHARACTERISTIC_UUID = UUID.fromString("2f6a8b31-7b6a-4d65-9d7f-9f2e1f0b3601");
    public static final UUID ACK_CHARACTERISTIC_UUID = UUID.fromString("2f6a8b32-7b6a-4d65-9d7f-9f2e1f0b3601");
    private static final String TAG = "EmergencyRelayManager";
    private static final long SCAN_REPORT_WINDOW_MS = 30_000L;
    private static final long RATE_LIMIT_MS = 10_000L;

    public enum BluetoothState { UNSUPPORTED, OFF, READY, NO_PERMISSION }

    public static final class RelayStatus {
        public final BluetoothState bluetoothState;
        public final boolean participationEnabled;
        public final boolean scanning;
        public final int nearbyDeviceCount; // measured from recent scan results
        public final String lastAction;
        public RelayStatus(BluetoothState bluetoothState, boolean participationEnabled, boolean scanning, int nearbyDeviceCount, String lastAction) {
            this.bluetoothState = bluetoothState; this.participationEnabled = participationEnabled;
            this.scanning = scanning; this.nearbyDeviceCount = nearbyDeviceCount; this.lastAction = lastAction;
        }
    }

    private final Context appContext;
    private final EmergencyRelayRepository repository;
    private final EmergencyRelayPreferences preferences;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final MutableLiveData<RelayStatus> statusLive = new MutableLiveData<>();
    private final Map<String, Long> seenEventIds = new LinkedHashMap<>();
    private final Map<String, Long> recentDevices = new LinkedHashMap<>();
    private long lastForwardMs = 0L;
    private long lastConnectMs = 0L;
    private boolean participationEnabled;
    private boolean restoringPendingOutbound;
    private BluetoothLeScanner scanner;
    private BluetoothLeAdvertiser advertiser;
    private BluetoothGattServer gattServer;
    private ScanCallback scanCallback;
    private AdvertiseCallback advertiseCallback;
    @Nullable private EmergencyRelayMessage currentOutbound;
    private final Runnable expiryCheck = new Runnable() {
        @Override public void run() {
            synchronized (EmergencyRelayManager.this) {
                if (!participationEnabled) return;
                long now = System.currentTimeMillis();
                if (currentOutbound != null && currentOutbound.isExpired(now)) {
                    repository.markStatus(currentOutbound.eventId, "EXPIRED", null);
                    currentOutbound = null;
                    stopAdvertising();
                    restorePendingOutbound();
                }
                mainHandler.postDelayed(this, 5_000L);
            }
        }
    };

    public EmergencyRelayManager(Context context, EmergencyRelayRepository repository) {
        this.appContext = context.getApplicationContext();
        this.repository = repository;
        this.preferences = new EmergencyRelayPreferences(appContext);
        statusLive.setValue(new RelayStatus(getBluetoothState(), false, false, 0, "Relay participation is off."));
    }

    public LiveData<RelayStatus> status() { return statusLive; }

    public synchronized void setParticipationEnabled(boolean enabled) {
        participationEnabled = enabled;
        if (enabled) start(); else stop("Relay participation turned off.");
    }

    public void refresh() { publishStatus(participationEnabled && scanner != null, lastAction()); }

    public boolean isParticipationEnabled() { return participationEnabled; }
    @Nullable public EmergencyRelayMessage getCurrentOutbound() { return currentOutbound; }

    public synchronized void start() {
        BluetoothState state = getBluetoothState();
        if (state != BluetoothState.READY) {
            stopRelayResources();
            publishStatus(false, messageForState(state));
            return;
        }
        startGattServer();
        startScan();
        mainHandler.removeCallbacks(expiryCheck);
        mainHandler.postDelayed(expiryCheck, 5_000L);
        if (currentOutbound != null && !currentOutbound.isExpired(System.currentTimeMillis())) {
            advertiseCurrent("Searching for nearby helpers.");
        } else {
            restorePendingOutbound();
            publishStatus(true, "Scanning for nearby participating devices.");
        }
    }

    public synchronized void stop(String reason) {
        participationEnabled = false;
        stopRelayResources();
        publishStatus(false, reason);
    }

    private void stopRelayResources() {
        mainHandler.removeCallbacks(expiryCheck);
        stopScan();
        stopAdvertising();
        stopGattServer();
    }

    public synchronized void broadcastSos(@NonNull EmergencyRelayMessage message) {
        currentOutbound = message;
        repository.saveIncoming(message, true, "CREATED", null);
        if (!participationEnabled) {
            repository.markStatus(message.eventId, "SOS_SAVED", null);
            publishStatus(false, "SOS saved on this phone. Relay participation is off.");
            return;
        }
        BluetoothState state = getBluetoothState();
        if (state != BluetoothState.READY) {
            stopRelayResources();
            repository.markStatus(message.eventId, "SOS_SAVED", null);
            publishStatus(false, "SOS saved on this phone. " + messageForState(state));
            return;
        }
        startGattServer();
        startScan();
        advertiseCurrent("SOS created. Searching for nearby helpers.");
        repository.markStatus(message.eventId, "PENDING_ACK", null);
    }

    @SuppressLint("MissingPermission")
    private void startGattServer() {
        if (!hasConnectPermission()) return;
        BluetoothManager manager = (BluetoothManager) appContext.getSystemService(Context.BLUETOOTH_SERVICE);
        if (manager == null || gattServer != null) return;
        try {
            gattServer = manager.openGattServer(appContext, new BluetoothGattServerCallback() {
                @Override
                public void onCharacteristicReadRequest(BluetoothDevice device, int requestId, int offset, BluetoothGattCharacteristic characteristic) {
                    if (gattServer == null) return;
                    if (MESSAGE_CHARACTERISTIC_UUID.equals(characteristic.getUuid())) {
                        EmergencyRelayMessage msg = currentOutbound;
                        byte[] value = msg == null || msg.isExpired(System.currentTimeMillis())
                                ? new byte[0] : msg.toJsonSafe().getBytes(StandardCharsets.UTF_8);
                        byte[] slice = slice(value, offset);
                        if (msg != null && value.length > 0) {
                            repository.recordDeliveryAttempt(
                                    msg.eventId, msg.hopCount, System.currentTimeMillis(), null);
                        }
                        try { gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice); }
                        catch (Exception e) { Log.w(TAG, "Could not answer relay read request", e); }
                    } else {
                        try { gattServer.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null); }
                        catch (Exception e) { Log.w(TAG, "Could not reject unknown relay read request", e); }
                    }
                }

                @Override
                public void onCharacteristicWriteRequest(BluetoothDevice device, int requestId,
                                                         BluetoothGattCharacteristic characteristic,
                                                         boolean preparedWrite, boolean responseNeeded,
                                                         int offset, byte[] value) {
                    if (gattServer == null) return;
                    EmergencyRelayAcknowledgement ack = ACK_CHARACTERISTIC_UUID.equals(characteristic.getUuid())
                            && !preparedWrite && offset == 0 && value != null
                            ? EmergencyRelayAcknowledgement.fromPayload(
                                    new String(value, StandardCharsets.UTF_8))
                            : null;
                    EmergencyRelayMessage outbound = currentOutbound;
                    boolean valid = ack != null && outbound != null
                            && ack.eventId.equals(outbound.eventId)
                            && !outbound.isExpired(System.currentTimeMillis());
                    int response = valid ? BluetoothGatt.GATT_SUCCESS : BluetoothGatt.GATT_FAILURE;
                    if (responseNeeded) {
                        try { gattServer.sendResponse(device, requestId, response, offset, null); }
                        catch (Exception e) { Log.w(TAG, "Could not respond to relay acknowledgement", e); }
                    }
                    if (!valid) return;
                    repository.markAcknowledged(ack.eventId, ack.recipientDeviceId, result -> {
                        if (result == null || !result.isSuccess()) {
                            Log.w(TAG, "Could not persist relay acknowledgement.");
                            publishStatus(scanner != null, "Peer acknowledgement received but could not be saved.");
                            return;
                        }
                        synchronized (EmergencyRelayManager.this) {
                            if (currentOutbound != null
                                    && currentOutbound.eventId.equals(ack.eventId)) {
                                currentOutbound = null;
                                stopAdvertising();
                            }
                            publishStatus(scanner != null,
                                    "App-level receipt acknowledged by peer "
                                            + shortId(ack.recipientDeviceId)
                                            + "; peer identity is not authenticated.");
                            restorePendingOutbound();
                        }
                    });
                }
            });
            if (gattServer == null) return;
            BluetoothGattService service = new BluetoothGattService(SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY);
            BluetoothGattCharacteristic characteristic = new BluetoothGattCharacteristic(
                    MESSAGE_CHARACTERISTIC_UUID,
                    BluetoothGattCharacteristic.PROPERTY_READ,
                    BluetoothGattCharacteristic.PERMISSION_READ);
            service.addCharacteristic(characteristic);
            BluetoothGattCharacteristic acknowledgementCharacteristic =
                    new BluetoothGattCharacteristic(
                            ACK_CHARACTERISTIC_UUID,
                            BluetoothGattCharacteristic.PROPERTY_WRITE,
                            BluetoothGattCharacteristic.PERMISSION_WRITE);
            service.addCharacteristic(acknowledgementCharacteristic);
            gattServer.addService(service);
        } catch (Exception e) {
            Log.w(TAG, "GATT server unavailable", e);
        }
    }

    private byte[] slice(byte[] value, int offset) {
        if (offset >= value.length) return new byte[0];
        int len = Math.min(value.length - offset, 512);
        byte[] out = new byte[len];
        System.arraycopy(value, offset, out, 0, len);
        return out;
    }

    @SuppressLint("MissingPermission")
    private void startScan() {
        if (!hasScanPermission()) { publishStatus(false, messageForState(BluetoothState.NO_PERMISSION)); return; }
        BluetoothAdapter adapter = adapter();
        if (adapter == null || !adapter.isEnabled()) { publishStatus(false, messageForState(getBluetoothState())); return; }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { publishStatus(false, "Bluetooth scanner unavailable."); return; }
        if (scanCallback != null) return;
        scanCallback = new ScanCallback() {
            @Override public void onScanResult(int callbackType, ScanResult result) { handleScanResult(result); }
            @Override public void onScanFailed(int errorCode) { publishStatus(scanner != null, "Nearby scan unavailable (" + errorCode + ")."); }
        };
        List<ScanFilter> filters = new ArrayList<>();
        filters.add(new ScanFilter.Builder().setServiceUuid(RELAY_SERVICE_UUID).build());
        ScanSettings settings = new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build();
        try {
            scanner.startScan(filters, settings, scanCallback);
        } catch (Exception e) {
            Log.w(TAG, "startScan failed", e);
            publishStatus(false, "Could not start nearby scan.");
        }
    }

    private void handleScanResult(ScanResult result) {
        if (result == null || result.getDevice() == null) return;
        String deviceKey = result.getDevice().getAddress();
        recentDevices.put(deviceKey, System.currentTimeMillis());
        pruneRecentDevices();
        publishStatus(true, "Nearby participating device detected. Checking relay message.");
        fetchMessageFromDevice(result.getDevice());
    }

    @SuppressLint("MissingPermission")
    private void fetchMessageFromDevice(BluetoothDevice device) {
        if (!hasConnectPermission()) return;
        long now = System.currentTimeMillis();
        if (now - lastConnectMs < 2000L) return; // avoid connection flood
        lastConnectMs = now;
        try {
            device.connectGatt(appContext, false, new BluetoothGattCallback() {
                @Override
                public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        try { gatt.discoverServices(); } catch (Exception e) { closeGatt(gatt); }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        closeGatt(gatt);
                    }
                }
                @Override
                public void onServicesDiscovered(BluetoothGatt gatt, int status) {
                    if (status != BluetoothGatt.GATT_SUCCESS) { closeGatt(gatt); return; }
                    BluetoothGattService service = gatt.getService(SERVICE_UUID);
                    if (service == null) { closeGatt(gatt); return; }
                    BluetoothGattCharacteristic c = service.getCharacteristic(MESSAGE_CHARACTERISTIC_UUID);
                    if (c == null) { closeGatt(gatt); return; }
                    try { gatt.readCharacteristic(c); } catch (Exception e) { closeGatt(gatt); }
                }
                @Override
                public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
                    if (status == BluetoothGatt.GATT_SUCCESS && MESSAGE_CHARACTERISTIC_UUID.equals(characteristic.getUuid())) {
                        byte[] value = characteristic.getValue();
                        if (value != null && value.length > 0) {
                            handleIncomingPayload(new String(value, StandardCharsets.UTF_8), gatt);
                            return;
                        }
                    }
                    closeGatt(gatt);
                }

                @Override
                public void onCharacteristicWrite(BluetoothGatt gatt,
                                                  BluetoothGattCharacteristic characteristic,
                                                  int status) {
                    if (ACK_CHARACTERISTIC_UUID.equals(characteristic.getUuid())
                            && status == BluetoothGatt.GATT_SUCCESS) {
                        publishStatus(scanner != null, "Receipt acknowledgement sent; sender confirmation is pending.");
                    }
                    closeGatt(gatt);
                }
            });
        } catch (Exception e) {
            Log.w(TAG, "connectGatt failed", e);
        }
    }

    @SuppressLint("MissingPermission")
    private void closeGatt(BluetoothGatt gatt) {
        try { gatt.close(); } catch (Exception ignored) {}
    }

    private synchronized void handleIncomingPayload(@NonNull String json, @NonNull BluetoothGatt gatt) {
        EmergencyRelayMessage msg = EmergencyRelayMessage.fromJsonString(json, System.currentTimeMillis());
        if (msg == null) {
            publishStatus(true, "Ignored invalid, malformed, or expired relay message.");
            closeGatt(gatt);
            return;
        }
        if (seenEventIds.containsKey(msg.eventId)) {
            publishStatus(true, "Duplicate relay message ignored.");
            sendAcknowledgement(gatt, msg.eventId);
            return;
        }
        repository.saveIncoming(msg, false, "RECEIVED", result -> {
            if (result == null || result.value() == null
                    || result.outcome() == com.roadguard360.app.models.OperationResult.Outcome.FAILURE) {
                publishStatus(scanner != null, "Relay message received but local storage failed; no acknowledgement sent.");
                closeGatt(gatt);
                return;
            }
            seenEventIds.put(msg.eventId, System.currentTimeMillis());
            sendAcknowledgement(gatt, msg.eventId);
            if (result.isSuccess()) {
                publishStatus(scanner != null, "SOS relay message stored locally; sending app-level receipt acknowledgement.");
                maybeForward(msg);
            } else {
                publishStatus(scanner != null, "Duplicate SOS relay message acknowledged without creating another record.");
            }
        });
    }

    @SuppressLint("MissingPermission")
    private void sendAcknowledgement(BluetoothGatt gatt, String eventId) {
        BluetoothGattService service = gatt.getService(SERVICE_UUID);
        BluetoothGattCharacteristic characteristic = service == null
                ? null : service.getCharacteristic(ACK_CHARACTERISTIC_UUID);
        if (characteristic == null) {
            closeGatt(gatt);
            publishStatus(scanner != null, "Peer does not support relay acknowledgements; delivery remains unconfirmed.");
            return;
        }
        try {
            String json = new EmergencyRelayAcknowledgement(
                    eventId, preferences.getOrCreateDeviceId(), System.currentTimeMillis()).toPayload();
            byte[] value = json.getBytes(StandardCharsets.UTF_8);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                int status = gatt.writeCharacteristic(
                        characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                if (status != BluetoothStatusCodes.SUCCESS) {
                    closeGatt(gatt);
                    publishStatus(scanner != null, "Could not send relay acknowledgement; delivery remains pending.");
                }
            } else {
                characteristic.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                characteristic.setValue(value);
                if (!gatt.writeCharacteristic(characteristic)) {
                    closeGatt(gatt);
                    publishStatus(scanner != null, "Could not send relay acknowledgement; delivery remains pending.");
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not prepare relay acknowledgement", e);
            closeGatt(gatt);
            publishStatus(scanner != null, "Could not prepare relay acknowledgement; delivery remains pending.");
        }
    }

    private synchronized void restorePendingOutbound() {
        if (!participationEnabled || currentOutbound != null || restoringPendingOutbound) return;
        restoringPendingOutbound = true;
        repository.loadLatestPendingLocal(System.currentTimeMillis(), result -> {
            restoringPendingOutbound = false;
            if (!participationEnabled || currentOutbound != null || result == null
                    || !result.isSuccess() || result.value() == null) return;
            EmergencyRelayEvent event = result.value();
            EmergencyRelayMessage message = EmergencyRelayMessage.fromJsonString(
                    event.messagePayloadJson, System.currentTimeMillis());
            if (message == null) {
                repository.markStatus(event.eventId, "DELIVERY_UNCONFIRMED", null);
                publishStatus(scanner != null, "A pending relay could not be restored; it remains unconfirmed.");
                return;
            }
            currentOutbound = message;
            advertiseCurrent("Retrying pending SOS until receipt acknowledgement or expiry.");
        });
    }

    private void maybeForward(@NonNull EmergencyRelayMessage msg) {
        if (!participationEnabled) return;
        long now = System.currentTimeMillis();
        if (!msg.canForward(now)) {
            repository.markStatus(msg.eventId, msg.isExpired(now) ? "EXPIRED" : "DELIVERY_UNCONFIRMED", null);
            return;
        }
        if (now - lastForwardMs < RATE_LIMIT_MS) {
            repository.markStatus(msg.eventId, "RECEIVED", null);
            return;
        }
        currentOutbound = msg.forwardedCopy();
        advertiseCurrent("Message forwarded to nearby participating devices (best effort).");
        repository.markForwarded(currentOutbound, 1, now, null);
        lastForwardMs = now;
    }

    @SuppressLint("MissingPermission")
    private void advertiseCurrent(String action) {
        if (currentOutbound == null) return;
        if (currentOutbound.isExpired(System.currentTimeMillis())) {
            repository.markStatus(currentOutbound.eventId, "EXPIRED", null);
            currentOutbound = null;
            publishStatus(scanner != null, "Relay message expired before delivery.");
            return;
        }
        if (!hasAdvertisePermission()) { publishStatus(scanner != null, messageForState(BluetoothState.NO_PERMISSION)); return; }
        BluetoothAdapter adapter = adapter();
        if (adapter == null || !adapter.isEnabled()) { publishStatus(scanner != null, messageForState(getBluetoothState())); return; }
        advertiser = adapter.getBluetoothLeAdvertiser();
        if (advertiser == null) { publishStatus(scanner != null, "BLE advertising unavailable on this device."); return; }
        stopAdvertising();
        AdvertiseSettings settings = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_POWER)
                .setConnectable(true)
                .setTimeout(0)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_LOW)
                .build();
        AdvertiseData data = new AdvertiseData.Builder()
                .addServiceUuid(RELAY_SERVICE_UUID)
                .setIncludeDeviceName(false)
                .build();
        advertiseCallback = new AdvertiseCallback() {
            @Override public void onStartSuccess(AdvertiseSettings settingsInEffect) { publishStatus(scanner != null, action); }
            @Override public void onStartFailure(int errorCode) { publishStatus(scanner != null, "Could not advertise SOS (" + errorCode + "). Message remains saved locally."); }
        };
        try {
            advertiser.startAdvertising(settings, data, advertiseCallback);
        } catch (Exception e) {
            Log.w(TAG, "advertise failed", e);
            publishStatus(scanner != null, "Could not advertise SOS. Message remains saved locally.");
        }
    }

    @SuppressLint("MissingPermission")
    private void stopScan() {
        if (scanner != null && scanCallback != null && hasScanPermission()) {
            try { scanner.stopScan(scanCallback); } catch (Exception ignored) {}
        }
        scanCallback = null;
        scanner = null;
    }

    @SuppressLint("MissingPermission")
    private void stopAdvertising() {
        if (advertiser != null && advertiseCallback != null && hasAdvertisePermission()) {
            try { advertiser.stopAdvertising(advertiseCallback); } catch (Exception ignored) {}
        }
        advertiseCallback = null;
        advertiser = null;
    }

    @SuppressLint("MissingPermission")
    private void stopGattServer() {
        if (gattServer != null) {
            try {
                gattServer.clearServices();
                gattServer.close();
            } catch (SecurityException e) {
                Log.w(TAG, "Permission prevented closing GATT server cleanly", e);
            } catch (IllegalStateException e) {
                Log.w(TAG, "GATT server was already closed", e);
            }
        }
        gattServer = null;
    }

    public BluetoothState getBluetoothState() {
        BluetoothAdapter a = adapter();
        if (a == null) return BluetoothState.UNSUPPORTED;
        if (!hasScanPermission()) return BluetoothState.NO_PERMISSION;
        return a.isEnabled() ? BluetoothState.READY : BluetoothState.OFF;
    }

    @Nullable
    private BluetoothAdapter adapter() {
        BluetoothManager manager = (BluetoothManager) appContext.getSystemService(Context.BLUETOOTH_SERVICE);
        return manager == null ? null : manager.getAdapter();
    }

    public boolean hasRequiredPermissions() { return hasScanPermission(); }

    public static String[] requiredPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return new String[] { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT };
        }
        return new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
    }

    private boolean hasScanPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return has(Manifest.permission.BLUETOOTH_SCAN) && has(Manifest.permission.BLUETOOTH_ADVERTISE) && has(Manifest.permission.BLUETOOTH_CONNECT);
        }
        return has(Manifest.permission.ACCESS_FINE_LOCATION);
    }
    private boolean hasConnectPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return has(Manifest.permission.BLUETOOTH_CONNECT);
        return true;
    }
    private boolean hasAdvertisePermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return has(Manifest.permission.BLUETOOTH_ADVERTISE);
        return true;
    }

    private boolean has(String perm) {
        return ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED;
    }

    private void publishStatus(boolean scanning, String action) {
        pruneRecentDevices();
        statusLive.postValue(new RelayStatus(getBluetoothState(), participationEnabled, scanning, recentDevices.size(), action));
    }

    private String lastAction() {
        RelayStatus current = statusLive.getValue();
        return current == null ? "" : current.lastAction;
    }

    private static String shortId(String deviceId) {
        return deviceId.length() <= 8 ? deviceId : deviceId.substring(0, 8);
    }

    private void pruneRecentDevices() {
        long now = System.currentTimeMillis();
        List<String> remove = new ArrayList<>();
        for (Map.Entry<String, Long> e : recentDevices.entrySet()) if (now - e.getValue() > SCAN_REPORT_WINDOW_MS) remove.add(e.getKey());
        for (String k : remove) recentDevices.remove(k);
    }

    private String messageForState(BluetoothState state) {
        switch (state) {
            case UNSUPPORTED: return "Bluetooth is not available on this device.";
            case OFF: return "Turn Bluetooth on to use Emergency Relay.";
            case NO_PERMISSION: return "Nearby/Bluetooth permission is required for Emergency Relay.";
            case READY:
            default: return "Bluetooth is ready.";
        }
    }
}
