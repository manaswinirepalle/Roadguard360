package com.roadguard360.app.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Handler;
import android.os.Looper;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.roadguard360.app.data.EmergencyContactRepository;
import com.roadguard360.app.database.dao.CrashEventDao;
import com.roadguard360.app.database.dao.EmergencyContactDao;
import com.roadguard360.app.database.entity.CrashEvent;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.database.entity.UserSafetyProfile;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Instrumented checks for Module 10 local storage. These require a real Android
 * runtime (Room/SQLite) and are compile-verified here; run them on a device or
 * emulator with AndroidJUnit4 before making a release claim.
 */
@RunWith(AndroidJUnit4.class)
public class Module10DatabaseInstrumentedTest {

    private static final String MIGRATION_DB = "roadguard_module10_migration_test.db";
    private static final String CRUD_DB = "roadguard_module10_crud_test.db";

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        context.deleteDatabase(MIGRATION_DB);
        context.deleteDatabase(CRUD_DB);
    }

    @After
    public void tearDown() {
        context.deleteDatabase(MIGRATION_DB);
        context.deleteDatabase(CRUD_DB);
    }

    @Test
    public void migration2To3_preservesRowsAndCreatesModule10Tables() {
        SQLiteDatabase legacy = SQLiteDatabase.openOrCreateDatabase(
                context.getDatabasePath(MIGRATION_DB), null);
        try {
            legacy.setVersion(2);
            legacy.execSQL("CREATE TABLE `saved_hazards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`hazardType` TEXT NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, "
                    + "`description` TEXT NOT NULL, `reportedAt` INTEGER NOT NULL, `lastUpdatedAt` INTEGER NOT NULL, "
                    + "`verificationStatus` TEXT NOT NULL, `source` TEXT NOT NULL)");
            legacy.execSQL("CREATE INDEX `index_saved_hazards_hazardType` ON `saved_hazards` (`hazardType`)");
            legacy.execSQL("CREATE INDEX `index_saved_hazards_reportedAt` ON `saved_hazards` (`reportedAt`)");
            legacy.execSQL("CREATE INDEX `index_saved_hazards_latitude_longitude` "
                    + "ON `saved_hazards` (`latitude`, `longitude`)");
            legacy.execSQL("CREATE TABLE `offline_routes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`routeName` TEXT NOT NULL, `startLatitude` REAL NOT NULL, `startLongitude` REAL NOT NULL, "
                    + "`destinationLatitude` REAL NOT NULL, `destinationLongitude` REAL NOT NULL, "
                    + "`downloadedAt` INTEGER NOT NULL, `lastUpdatedAt` INTEGER NOT NULL, "
                    + "`isAvailableOffline` INTEGER NOT NULL)");
            legacy.execSQL("CREATE INDEX `index_offline_routes_isAvailableOffline` "
                    + "ON `offline_routes` (`isAvailableOffline`)");
            legacy.execSQL("CREATE INDEX `index_offline_routes_downloadedAt` "
                    + "ON `offline_routes` (`downloadedAt`)");
            legacy.execSQL("CREATE TABLE `pending_reports` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                    + "`reportType` TEXT NOT NULL, `description` TEXT NOT NULL, `latitude` REAL, "
                    + "`longitude` REAL, `localImagePath` TEXT, `createdAt` INTEGER NOT NULL, "
                    + "`syncStatus` TEXT NOT NULL)");
            legacy.execSQL("CREATE INDEX `index_pending_reports_syncStatus` "
                    + "ON `pending_reports` (`syncStatus`)");
            legacy.execSQL("CREATE INDEX `index_pending_reports_createdAt` "
                    + "ON `pending_reports` (`createdAt`)");
            legacy.execSQL("CREATE INDEX `index_pending_reports_reportType_description` "
                    + "ON `pending_reports` (`reportType`, `description`)");
            legacy.execSQL("CREATE TABLE `user_safety_profile` (`id` INTEGER NOT NULL, `displayName` TEXT NOT NULL, "
                    + "`preferredLanguage` TEXT NOT NULL, `emergencyContact` TEXT, `emergencyPreferences` TEXT NOT NULL, "
                    + "PRIMARY KEY(`id`))");
            legacy.execSQL("CREATE TABLE `emergency_relay_events` ("
                    + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `eventId` TEXT NOT NULL, "
                    + "`createdAtMs` INTEGER NOT NULL, `expiresAtMs` INTEGER NOT NULL, `status` TEXT NOT NULL, "
                    + "`hopCount` INTEGER NOT NULL, `relayAttempts` INTEGER NOT NULL, "
                    + "`lastRelayAttemptMs` INTEGER NOT NULL, `acknowledged` INTEGER NOT NULL, "
                    + "`severity` TEXT NOT NULL, `hasLocation` INTEGER NOT NULL, `latitude` REAL, "
                    + "`longitude` REAL, `locationTimestampMs` INTEGER NOT NULL, `description` TEXT, "
                    + "`originatedLocally` INTEGER NOT NULL)");
            legacy.execSQL("CREATE UNIQUE INDEX `index_emergency_relay_events_eventId` "
                    + "ON `emergency_relay_events` (`eventId`)");
            legacy.execSQL("CREATE INDEX `index_emergency_relay_events_createdAtMs` "
                    + "ON `emergency_relay_events` (`createdAtMs`)");
            legacy.execSQL("INSERT INTO `emergency_relay_events` (`eventId`, `createdAtMs`, `expiresAtMs`, "
                    + "`status`, `hopCount`, `relayAttempts`, `lastRelayAttemptMs`, `acknowledged`, "
                    + "`severity`, `hasLocation`, `latitude`, `longitude`, `locationTimestampMs`, "
                    + "`description`, `originatedLocally`) VALUES "
                    + "('legacy-relay-event', 1000, 2000, 'RECEIVED', 1, 0, 0, 0, "
                    + "'HIGH', 0, NULL, NULL, 0, NULL, 0)");
            legacy.execSQL("INSERT INTO `user_safety_profile` (`id`, `displayName`, `preferredLanguage`, "
                    + "`emergencyContact`, `emergencyPreferences`) VALUES (1, 'Existing Rider', 'en', '9876543210', 'local')");
            legacy.execSQL("INSERT INTO `saved_hazards` (`hazardType`, `latitude`, `longitude`, `description`, "
                    + "`reportedAt`, `lastUpdatedAt`, `verificationStatus`, `source`) "
                    + "VALUES ('POTHOLE', 18.52, 73.85, 'Existing hazard', 1000, 1000, 'UNVERIFIED', 'RIDER_REPORT')");
        } finally {
            legacy.close();
        }

        AppDatabase migrated = Room.databaseBuilder(context, AppDatabase.class, MIGRATION_DB)
                .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3,
                        AppDatabase.MIGRATION_3_4)
                .allowMainThreadQueries()
                .build();
        try {
            UserSafetyProfile profile = migrated.safetyProfileDao().getNow();
            assertNotNull(profile);
            assertEquals("Existing Rider", profile.displayName);
            assertEquals("9876543210", profile.emergencyContact);
            assertEquals(1, migrated.hazardDao().countNow());

            // New tables exist and are empty after migration; old rows were not dropped.
            assertEquals(0, migrated.emergencyContactDao().getAllNow().size());
            assertNull(migrated.crashEventDao().getLatestNow());
            com.roadguard360.app.database.entity.EmergencyRelayEvent legacyRelay =
                    migrated.emergencyRelayDao().findByEventId("legacy-relay-event");
            assertNotNull(legacyRelay);
            assertEquals("RECEIVED", legacyRelay.status);
            assertEquals("", legacyRelay.senderDeviceId);
            assertNull(legacyRelay.acknowledgedByDeviceId);
            assertNull(legacyRelay.messagePayloadJson);
        } finally {
            migrated.close();
        }
    }

    @Test
    public void emergencyContactCrud_primaryAndDuplicateHandling() {
        AppDatabase db = Room.databaseBuilder(context, AppDatabase.class, CRUD_DB)
                .allowMainThreadQueries()
                .build();
        try {
            EmergencyContactDao dao = db.emergencyContactDao();
            EmergencyContactRepository repo = new EmergencyContactRepository(
                    db, Runnable::run, new Handler(Looper.getMainLooper()));

            repo.save(null, "Amma", "98765 43210", "Mother", false, null);
            assertEquals(1, dao.getAllNow().size());
            assertNotNull(dao.getPrimaryNow());
            assertEquals("9876543210", dao.getPrimaryNow().phoneNumber);
            long ammaId = dao.getPrimaryNow().id;
            repo.save(ammaId, "Amma", "9876543210", "Mother", false, null);
            assertEquals("Amma", dao.getPrimaryNow().name);

            repo.save(null, "Friend", "98765-43210", "Friend", true, null);
            // Duplicate phone must be rejected without changing the existing primary.
            assertEquals(1, dao.getAllNow().size());
            assertEquals("Amma", dao.getPrimaryNow().name);

            repo.save(null, "Brother", "9123456789", "Brother", true, null);
            assertEquals(2, dao.getAllNow().size());
            assertEquals("Brother", dao.getPrimaryNow().name);

            long brotherId = dao.getPrimaryNow().id;
            repo.save(brotherId, "Brother", "9123456789", "Sibling", false, null);
            assertEquals("Amma", dao.getPrimaryNow().name);

            ammaId = dao.getPrimaryNow().id;
            repo.delete(ammaId, null);
            assertEquals(1, dao.getAllNow().size());
            assertEquals("Brother", dao.getPrimaryNow().name);

            repo.delete(brotherId, null);
            assertEquals(0, dao.getAllNow().size());
            assertNull(dao.getPrimaryNow());
        } finally {
            db.close();
        }
    }

    @Test
    public void crashEvent_persistsOutcomeAndLocationFields() {
        AppDatabase db = Room.databaseBuilder(context, AppDatabase.class, CRUD_DB)
                .allowMainThreadQueries()
                .build();
        try {
            CrashEventDao dao = db.crashEventDao();
            CrashEvent event = new CrashEvent();
            event.createdAt = 1_700_000_000_000L;
            event.outcome = CrashEvent.OUTCOME_COUNTDOWN_EXPIRED;
            event.peakAccelerationMps2 = 22.5f;
            event.peakRotationRadPerSec = 7.2f;
            event.latitude = 18.52;
            event.longitude = 73.85;
            event.locationTimestampMs = 1_699_999_995_000L;
            event.usedLastKnownLocation = true;
            event.note = "instrumented test";

            long id = dao.insert(event);
            assertTrue(id > 0);
            CrashEvent stored = dao.getById(id);
            assertNotNull(stored);
            assertEquals(CrashEvent.OUTCOME_COUNTDOWN_EXPIRED, stored.outcome);
            assertEquals(22.5f, stored.peakAccelerationMps2, 0.001f);
            assertTrue(stored.usedLastKnownLocation);
            assertEquals(Double.valueOf(18.52), stored.latitude);
        } finally {
            db.close();
        }
    }
}
