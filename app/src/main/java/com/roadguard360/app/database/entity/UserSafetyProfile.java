package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * The rider's local safety preferences. Exactly one row exists, with the fixed
 * key {@link #PROFILE_ID}.
 *
 * <p>The emergency contact is private data: it is stored only in the app's
 * private database, is excluded from Android backup, and must never be logged
 * or placed in a content description. This app stores no passwords.</p>
 */
@Entity(tableName = "user_safety_profile")
public class UserSafetyProfile {

    public static final int PROFILE_ID = 1;

    @PrimaryKey
    public int id = PROFILE_ID;

    @NonNull
    public String displayName = "";

    /** BCP-47 language tag, for example "en" or "hi". */
    @NonNull
    public String preferredLanguage = "en";

    @Nullable
    public String emergencyContact;

    /** Free-form preferences such as "call first" or "SMS with location". */
    @NonNull
    public String emergencyPreferences = "";

    @NonNull
    public static UserSafetyProfile create(
            @NonNull String displayName,
            @NonNull String preferredLanguage,
            @Nullable String emergencyContact,
            @NonNull String emergencyPreferences) {
        UserSafetyProfile profile = new UserSafetyProfile();
        profile.id = PROFILE_ID;
        profile.displayName = displayName;
        profile.preferredLanguage = preferredLanguage;
        profile.emergencyContact = emergencyContact;
        profile.emergencyPreferences = emergencyPreferences;
        return profile;
    }
}
