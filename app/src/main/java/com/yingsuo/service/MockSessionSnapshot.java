package com.yingsuo.service;

import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class MockSessionSnapshot {
    private final MockMode mode;
    private final long sessionEpoch;
    private final long revision;
    private final double wgsLng;
    private final double wgsLat;
    private final double alt;
    private final float bearing;
    private final double speedMps;
    private final RouteSnapshot routeSnapshot;
    private final List<RoutePoint> routePoints;
    private final MockTransitionReason transitionReason;
    private final ProviderHealth.Status providerHealth;

    public MockSessionSnapshot(
            MockMode mode,
            long sessionEpoch,
            long revision,
            double wgsLng,
            double wgsLat,
            double alt,
            float bearing,
            double speedMps,
            RouteSnapshot routeSnapshot,
            List<RoutePoint> routePoints,
            MockTransitionReason transitionReason
    ) {
        this(mode, sessionEpoch, revision, wgsLng, wgsLat, alt, bearing, speedMps,
                routeSnapshot, routePoints, transitionReason, ProviderHealth.Status.HEALTHY);
    }

    public MockSessionSnapshot(
            MockMode mode,
            long sessionEpoch,
            long revision,
            double wgsLng,
            double wgsLat,
            double alt,
            float bearing,
            double speedMps,
            RouteSnapshot routeSnapshot,
            List<RoutePoint> routePoints,
            MockTransitionReason transitionReason,
            ProviderHealth.Status providerHealth
    ) {
        this.mode = mode != null ? mode : MockMode.IDLE;
        this.sessionEpoch = sessionEpoch;
        this.revision = revision;
        this.wgsLng = wgsLng;
        this.wgsLat = wgsLat;
        this.alt = alt;
        this.bearing = bearing;
        this.speedMps = speedMps;
        this.routeSnapshot = routeSnapshot;
        // 路线点列表由状态机持有且不可变，快照直接共享引用，避免每次 tick 复制整表
        this.routePoints = routePoints == null ? Collections.emptyList() : routePoints;
        this.transitionReason = transitionReason != null ? transitionReason : MockTransitionReason.NONE;
        this.providerHealth = providerHealth != null ? providerHealth : ProviderHealth.Status.HEALTHY;
    }

    public ProviderHealth.Status getProviderHealthStatus() {
        return providerHealth;
    }

    public MockSessionSnapshot withProviderHealth(ProviderHealth.Status status) {
        return new MockSessionSnapshot(mode, sessionEpoch, revision, wgsLng, wgsLat, alt, bearing,
                speedMps, routeSnapshot, routePoints, transitionReason, status);
    }

    public MockMode getMode() {
        return mode;
    }

    public long getSessionEpoch() {
        return sessionEpoch;
    }

    public long getRevision() {
        return revision;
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
