package com.roadguard360.app;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatDelegate;

import com.roadguard360.app.data.CrashEventRepository;
import com.roadguard360.app.data.EmergencyContactRepository;
import com.roadguard360.app.data.EmergencyRelayRepository;
import com.roadguard360.app.data.HazardRepository;
import com.roadguard360.app.data.LocalDataSummaryRepository;
import com.roadguard360.app.data.OfflinePackRepository;
import com.roadguard360.app.data.ReportRepository;
import com.roadguard360.app.data.RouteRepository;
import com.roadguard360.app.data.SafetyProfileRepository;
import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.services.ConnectivityMonitor;
import com.roadguard360.app.services.GpsStatusMonitor;
import com.roadguard360.app.services.RidingSessionManager;
import com.roadguard360.app.services.crash.CrashDetectionManager;
import com.roadguard360.app.services.relay.EmergencyRelayManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Application-wide composition root. Long-lived monitors and the local data
 * stack live here so screens never own system callbacks or database threads.
 */
public final class RoadGuardApplication extends Application {

    private final ExecutorService databaseExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private ConnectivityMonitor connectivityMonitor;
    private GpsStatusMonitor gpsStatusMonitor;
    private OfflinePackRepository offlinePackRepository;
    private HazardRepository hazardRepository;
    private RouteRepository routeRepository;
    private ReportRepository reportRepository;
    private SafetyProfileRepository safetyProfileRepository;
    private LocalDataSummaryRepository localDataSummaryRepository;
    private EmergencyRelayRepository emergencyRelayRepository;
    private EmergencyRelayManager emergencyRelayManager;
    private EmergencyContactRepository emergencyContactRepository;
    private CrashEventRepository crashEventRepository;
    private CrashDetectionManager crashDetectionManager;
    private RidingSessionManager ridingSessionManager;

    @Override
    public void onCreate() {
        super.onCreate();
        // The product is deliberately light-themed for high outdoor readability.
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);

        connectivityMonitor = new ConnectivityMonitor(this);
        gpsStatusMonitor = new GpsStatusMonitor(this);
        offlinePackRepository = new OfflinePackRepository(this);
        ridingSessionManager = new RidingSessionManager(this);

        AppDatabase database = AppDatabase.getInstance(this);
        hazardRepository = new HazardRepository(database, databaseExecutor, mainHandler);
        routeRepository = new RouteRepository(database, databaseExecutor, mainHandler);
        reportRepository = new ReportRepository(database, databaseExecutor, mainHandler);
        safetyProfileRepository =
                new SafetyProfileRepository(database, databaseExecutor, mainHandler);
        localDataSummaryRepository =
                new LocalDataSummaryRepository(database, databaseExecutor, mainHandler);
        emergencyRelayRepository = new EmergencyRelayRepository(database, databaseExecutor, mainHandler);
        emergencyRelayManager = new EmergencyRelayManager(this, emergencyRelayRepository);
        emergencyContactRepository = new EmergencyContactRepository(database, databaseExecutor, mainHandler);
        crashEventRepository = new CrashEventRepository(database, databaseExecutor, mainHandler);
        crashDetectionManager = new CrashDetectionManager(this);
    }

    public ConnectivityMonitor connectivityMonitor() {
        return connectivityMonitor;
    }

    public GpsStatusMonitor gpsStatusMonitor() {
        return gpsStatusMonitor;
    }

    public OfflinePackRepository offlinePackRepository() {
        return offlinePackRepository;
    }

    public HazardRepository hazardRepository() {
        return hazardRepository;
    }

    public RouteRepository routeRepository() {
        return routeRepository;
    }

    public ReportRepository reportRepository() {
        return reportRepository;
    }

    public SafetyProfileRepository safetyProfileRepository() {
        return safetyProfileRepository;
    }

    public LocalDataSummaryRepository localDataSummaryRepository() {
        return localDataSummaryRepository;
    }

    public EmergencyRelayRepository emergencyRelayRepository() { return emergencyRelayRepository; }
    public EmergencyRelayManager emergencyRelayManager() { return emergencyRelayManager; }
    public EmergencyContactRepository emergencyContactRepository() { return emergencyContactRepository; }
    public CrashEventRepository crashEventRepository() { return crashEventRepository; }
    public CrashDetectionManager crashDetectionManager() { return crashDetectionManager; }
    public RidingSessionManager ridingSessionManager() { return ridingSessionManager; }
}
