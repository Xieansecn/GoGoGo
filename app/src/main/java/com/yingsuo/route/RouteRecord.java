package com.yingsuo.route;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 本地保存的轨迹记录。
 */
public final class RouteRecord {
    private final long id;
    private final String name;
    private final List<RoutePoint> points;
    private final double distanceMeters;
    private final double defaultSpeed;
    private final RouteLoopMode loopMode;
    private final long updatedAt;

    public RouteRecord(
            long id,
            String name,
            List<RoutePoint> points,
            double distanceMeters,
            double defaultSpeed,
            RouteLoopMode loopMode,
            long updatedAt
    ) {
        this.id = id;
        this.name = name;
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
        this.distanceMeters = distanceMeters;
        this.defaultSpeed = defaultSpeed;
        this.loopMode = loopMode;
        this.updatedAt = updatedAt;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public List<RoutePoint> getPoints() {
        return points;
    }

    public double getDistanceMeters() {
        return distanceMeters;
    }

    public double getDefaultSpeed() {
        return defaultSpeed;
    }

    public RouteLoopMode getLoopMode() {
        return loopMode;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
