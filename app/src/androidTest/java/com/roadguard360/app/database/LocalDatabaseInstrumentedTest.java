package com.roadguard360.app.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.roadguard360.app.database.entity.PendingReport;
import com.roadguard360.app.database.entity.SavedHazard;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.ReportSource;
import com.roadguard360.app.models.ReportSyncStatus;
import com.roadguard360.app.models.VerificationStatus;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class LocalDatabaseInstrumentedTest {

    private Context context;
    private AppDatabase database;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void tearDown() {
        database.close();
    }

    @Test
    public void pendingReport_savesAndReadsBack() {
        PendingReport report = PendingReport.create(
                HazardCategory.POTHOLE,
                "Large pothole near the bus stop",
                null,
                null,
                null,
                1_700_000_000_000L);

        long id = database.reportDao().insert(report);

        assertTrue(id > 0);
        assertEquals(1, database.reportDao().countNow());
        assertEquals(1, database.reportDao().countByStatusNow(ReportSyncStatus.PENDING.name()));

        PendingReport stored = database.reportDao().findRecentDuplicate(
                HazardCategory.POTHOLE.name(),
                "Large pothole near the bus stop",
                1_699_999_970_000L);
        assertNotNull(stored);
        assertEquals(ReportSyncStatus.PENDING.name(), stored.syncStatus);
        assertNull(stored.latitude);
        assertNull(stored.longitude);
        assertNull(stored.localImagePath);
    }

    @Test
    public void savedHazard_defaultsAreLocalAndUnverified() {
        SavedHazard hazard = SavedHazard.create(
                HazardCategory.DANGEROUS_TURN,
                18.5204,
                73.8567,
                "Sharp turn with poor visibility",
                1_700_000_100_000L);

        long id = database.hazardDao().insert(hazard);

        assertTrue(id > 0);
        assertEquals(1, database.hazardDao().countNow());
        assertEquals(Long.valueOf(1_700_000_100_000L), database.hazardDao().maxLastUpdatedAt());
        assertEquals(VerificationStatus.UNVERIFIED.name(), hazard.verificationStatus);
        assertEquals(ReportSource.RIDER_REPORT.name(), hazard.source);
    }

    @Test
    public void reportPersistsAcrossDatabaseReopen() {
        context.deleteDatabase("roadguard_test_reopen.db");
        AppDatabase firstOpen = Room.databaseBuilder(context, AppDatabase.class,
                        "roadguard_test_reopen.db")
                .allowMainThreadQueries()
                .build();
        PendingReport report = PendingReport.create(
                HazardCategory.OBSTACLE,
                "Fallen branch blocking lane",
                null,
                null,
                null,
                1_700_000_200_000L);
        firstOpen.reportDao().insert(report);
        firstOpen.close();

        AppDatabase reopened = Room.databaseBuilder(context, AppDatabase.class,
                        "roadguard_test_reopen.db")
                .allowMainThreadQueries()
                .build();
        try {
            assertEquals(1, reopened.reportDao().countNow());
            PendingReport found = reopened.reportDao().findRecentDuplicate(
                    HazardCategory.OBSTACLE.name(),
                    "Fallen branch blocking lane",
                    0L);
            assertNotNull(found);
            assertEquals("Fallen branch blocking lane", found.description);
            assertEquals(ReportSyncStatus.PENDING.name(), found.syncStatus);
        } finally {
            reopened.close();
            context.deleteDatabase("roadguard_test_reopen.db");
        }
    }
}
