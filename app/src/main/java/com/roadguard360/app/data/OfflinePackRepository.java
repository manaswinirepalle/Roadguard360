package com.roadguard360.app.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.roadguard360.app.models.OfflinePackStatus;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reads the safety pack bundled inside the APK. No network access is involved,
 * which makes the readiness check meaningful when the device is offline.
 */
public final class OfflinePackRepository {

    public interface StatusCallback {
        void onStatusLoaded(OfflinePackStatus status);
    }

    private static final String PACK_PATH = "offline/emergency_contacts.json";

    private final Context appContext;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public OfflinePackRepository(Context context) {
        appContext = context.getApplicationContext();
    }

    public void loadStatus(StatusCallback callback) {
        ioExecutor.execute(() -> {
            OfflinePackStatus status = readStatus();
            mainHandler.post(() -> callback.onStatusLoaded(status));
        });
    }

    private OfflinePackStatus readStatus() {
        try (InputStream input = appContext.getAssets().open(PACK_PATH);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line);
            }

            JSONObject root = new JSONObject(json.toString());
            JSONArray contacts = root.optJSONArray("contacts");
            if (contacts == null) {
                return OfflinePackStatus.incomplete();
            }

            int validContacts = 0;
            for (int index = 0; index < contacts.length(); index++) {
                JSONObject contact = contacts.optJSONObject(index);
                if (contact != null
                        && !contact.optString("number").trim().isEmpty()
                        && !contact.optString("name").trim().isEmpty()) {
                    validContacts++;
                }
            }
            return validContacts > 0
                    ? OfflinePackStatus.ready(validContacts)
                    : OfflinePackStatus.incomplete();
        } catch (IOException | JSONException exception) {
            return OfflinePackStatus.unavailable();
        }
    }
}
