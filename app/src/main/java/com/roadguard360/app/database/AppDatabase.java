package com.roadguard360.app.database;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.roadguard360.app.database.dao.CrashEventDao;
import com.roadguard360.app.database.dao.EmergencyContactDao;
import com.roadguard360.app.database.dao.EmergencyRelayDao;
import com.roadguard360.app.database.dao.HazardDao;
import com.roadguard360.app.database.dao.ReportDao;
import com.roadguard360.app.database.dao.RouteDao;
import com.roadguard360.app.database.dao.SafetyProfileDao;
import com.roadguard360.app.database.entity.CrashEvent;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.database.entity.EmergencyRelayEvent;
import com.roadguard360.app.database.entity.OfflineRoute;
import com.roadguard360.app.database.entity.PendingReport;
import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.database.entity.UserSafetyProfile;

/**
 * The app's single Room database, stored in private app storage.
 *
 * <p>Destructive fallback is deliberately not enabled so a user's saved data is
 * never dropped. Schema changes require explicit migrations.</p>
 */
@Database(
        entities = {
                SavedHazard.class,
                OfflineRoute.class,
                PendingReport.class,
                UserSafetyProfile.class,
                EmergencyRelayEvent.class,
                EmergencyContact.class,
                CrashEvent.class
        },
        version = 4,
        exportSchema = true)
public abstract class AppDatabase extends RoomDatabase {

    public static final String DATABASE_NAME = "roadguard.db";

    private static volatile AppDatabase instance;

    static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `emergency_relay_events` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`eventId` TEXT NOT NULL, "
                    + "`createdAtMs` INTEGER NOT NULL, "
                    + "`expiresAtMs` INTEGER NOT NULL, "
                    + "`status` TEXT NOT NULL, "
                    + "`hopCount` INTEGER NOT NULL, "
                    + "`relayAttempts` INTEGER NOT NULL, "
                    + "`lastRelayAttemptMs` INTEGER NOT NULL, "
                    + "`acknowledged` INTEGER NOT NULL, "
                    + "`severity` TEXT NOT NULL, "
                    + "`hasLocation` INTEGER NOT NULL, "
                    + "`latitude` REAL, "
                    + "`longitude` REAL, "
                    + "`locationTimestampMs` INTEGER NOT NULL, "
                    + "`description` TEXT, "
                    + "`originatedLocally` INTEGER NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_emergency_relay_events_eventId` ON `emergency_relay_events` (`eventId`)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_emergency_relay_events_createdAtMs` ON `emergency_relay_events` (`createdAtMs`)");
        }
    };

    static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `emergency_contacts` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`name` TEXT NOT NULL, "
                    + "`phoneNumber` TEXT NOT NULL, "
                    + "`relationship` TEXT NOT NULL, "
                    + "`isPrimary` INTEGER NOT NULL, "
                    + "`createdAt` INTEGER NOT NULL)");
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_emergency_contacts_phoneNumber` ON `emergency_contacts` (`phoneNumber`)");
            database.execSQL("CREATE TABLE IF NOT EXISTS `crash_events` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`createdAt` INTEGER NOT NULL, "
                    + "`outcome` TEXT NOT NULL, "
                    + "`peakAccelerationMps2` REAL NOT NULL, "
                    + "`peakRotationRadPerSec` REAL NOT NULL, "
                    + "`latitude` REAL, "
                    + "`longitude` REAL, "
                    + "`locationTimestampMs` INTEGER NOT NULL, "
                    + "`usedLastKnownLocation` INTEGER NOT NULL, "
                    + "`note` TEXT NOT NULL)");
            database.execSQL("CREATE INDEX IF NOT EXISTS `index_crash_events_createdAt` ON `crash_events` (`createdAt`)");
        }
    };

    static final Migration MIGRATION_3_4 = new Migration(3, 4) {
        @Override
        public void migrate(SupportSQLiteDatabase database) {
            database.execSQL("ALTER TABLE `emergency_relay_events` "
                    + "ADD COLUMN `senderDeviceId` TEXT NOT NULL DEFAULT ''");
            database.execSQL("ALTER TABLE `emergency_relay_events` "
                    + "ADD COLUMN `acknowledgedByDeviceId` TEXT");
            database.execSQL("ALTER TABLE `emergency_relay_events` "
                    + "ADD COLUMN `messagePayloadJson` TEXT");
        }
    };

    public abstract HazardDao hazardDao();

    public abstract RouteDao routeDao();

    public abstract ReportDao reportDao();

    public abstract SafetyProfileDao safetyProfileDao();

    public abstract EmergencyRelayDao emergencyRelayDao();

    public abstract EmergencyContactDao emergencyContactDao();

    public abstract CrashEventDao crashEventDao();

    public static AppDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AppDatabase.class,
                                    DATABASE_NAME)
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                            .build();
                }
            }
        }
        return instance;
    }
}
