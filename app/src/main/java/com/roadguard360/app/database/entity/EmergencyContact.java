package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Local emergency contact. Stored only in private Room DB. */
@Entity(tableName = "emergency_contacts", indices = {@Index(value = {"phoneNumber"}, unique = true)})
public class EmergencyContact {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @NonNull public String name = "";
    @NonNull public String phoneNumber = "";
    @NonNull public String relationship = "";
    public boolean isPrimary;
    public long createdAt;

    @NonNull
    public static EmergencyContact create(@NonNull String name, @NonNull String phoneNumber,
                                          @NonNull String relationship, boolean isPrimary, long createdAt) {
        EmergencyContact c = new EmergencyContact();
        c.name = name.trim();
        c.phoneNumber = phoneNumber.trim();
        c.relationship = relationship == null ? "" : relationship.trim();
        c.isPrimary = isPrimary;
        c.createdAt = createdAt;
        return c;
    }
}
