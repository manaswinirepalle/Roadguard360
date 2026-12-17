package com.roadguard360.app.database.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A route record prepared for the offline navigation module. Module 02 only
 * stores metadata; it does not download map tiles or calculate a route.
 */
@Entity(
        tableName = "offline_routes",
        indices = {@Index("isAvailableOffline"), @Index("downloadedAt")})
public class OfflineRoute {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String routeName = "";

    public double startLatitude;

    public double startLongitude;

    public double destinationLatitude;

    public double destinationLongitude;

    public long downloadedAt;

    public long lastUpdatedAt;

    public boolean isAvailableOffline;

    @NonNull
    public static OfflineRoute create(
            @NonNull String routeName,
            double startLatitude,
            double startLongitude,
            double destinationLatitude,
            double destinationLongitude,
            long downloadedAt) {
        OfflineRoute route = new OfflineRoute();
        route.routeName = routeName;
        route.startLatitude = startLatitude;
        route.startLongitude = startLongitude;
        route.destinationLatitude = destinationLatitude;
        route.destinationLongitude = destinationLongitude;
        route.downloadedAt = downloadedAt;
        route.lastUpdatedAt = downloadedAt;
        route.isAvailableOffline = true;
        return route;
    }
}
