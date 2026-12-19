package com.yingsuo.service;

import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 位置模拟会话的不可变状态快照（单一事实来源输出）。
 */
public final class MockSessionSnapshot {
    private final MockMode mode;
    private final long sessionEpoch;
    private final double wgsLng;
    private final double wgsLat;
    private final double alt;
    private final float bearing;
    private final double speedMps;
    private final RouteSnapshot routeSnapshot;
    private final List<RoutePoint> routePoints;
    private final MockTransitionReason transitionReason;

    public MockSessionSnapshot(
            MockMode mode,
            long sessionEpoch,
            double wgsLng,
            double wgsLat,
            double alt,
            float bearing,
            double speedMps,
            RouteSnapshot routeSnapshot,
            List<RoutePoint> routePoints,
            MockTransitionReason transitionReason
    ) {
        this.mode = mode != null ? mode : MockMode.IDLE;
        this.sessionEpoch = sessionEpoch;
        this.wgsLng = wgsLng;
        this.wgsLat = wgsLat;
        this.alt = alt;
        this.bearing = bearing;
        this.speedMps = speedMps;
        this.routeSnapshot = routeSnapshot;
        this.routePoints = routePoints == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(routePoints));
        this.transitionReason = transitionReason != null ? transitionReason : MockTransitionReason.NONE;
    }

    public MockMode getMode() {
        return mode;
    }

    public long getSessionEpoch() {
        return sessionEpoch;
    }

    public double getWgsLng() {
        return wgsLng;
    }

    public double getWgsLat() {
        return wgsLat;
    }

    public double getAlt() {
        return alt;
    }

    public float getBearing() {
        return bearing;
    }

    public double getSpeedMps() {
        return speedMps;
    }

    public RouteSnapshot getRouteSnapshot() {
        return routeSnapshot;
    }

    public List<RoutePoint> getRoutePoints() {
        return routePoints;
    }

    public MockTransitionReason getTransitionReason() {
        return transitionReason;
    }

    public boolean isActive() {
        return mode != MockMode.IDLE;
    }

    public boolean isRouteMode() {
        return mode == MockMode.ROUTE_RUNNING
                || mode == MockMode.ROUTE_PAUSED
                || mode == MockMode.ROUTE_FINISHED;
    }
}
