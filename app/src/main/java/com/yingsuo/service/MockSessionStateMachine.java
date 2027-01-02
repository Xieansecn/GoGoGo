package com.yingsuo.service;

import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MockSessionStateMachine {
    private final RouteEngine routeEngine = new RouteEngine();

    private MockMode mode = MockMode.IDLE;
    private long sessionEpoch = 0L;
    private long revision = 0L;
    private double wgsLng;
    private double wgsLat;
    private double alt;
    private float bearing = 0f;
    private double speedMps = 0.0;
    private double defaultSingleSpeedMps;
    private MockTransitionReason transitionReason = MockTransitionReason.NONE;
    private List<RoutePoint> routePoints = Collections.emptyList();
    private RouteSnapshot routeSnapshot = null;

    public MockSessionStateMachine() {
        this(0.0, 0.0, 55.0, 1.2);
    }

    public MockSessionStateMachine(
            double initialLng,
            double initialLat,
            double initialAlt,
            double defaultSingleSpeedMps
    ) {
        this.wgsLng = initialLng;
        this.wgsLat = initialLat;
        this.alt = initialAlt;
        this.defaultSingleSpeedMps = Math.max(0.0, defaultSingleSpeedMps);
    }

    public synchronized MockMode getMode() {
        return mode;
    }

    public synchronized long getSessionEpoch() {
        return sessionEpoch;
    }

    public synchronized boolean isRouteMode() {
        return mode == MockMode.ROUTE_RUNNING
                || mode == MockMode.ROUTE_PAUSED
                || mode == MockMode.ROUTE_FINISHED;
    }

    public synchronized void setDefaultSingleSpeedMps(double speedMps) {
        this.defaultSingleSpeedMps = Math.max(0.0, speedMps);
        if (mode == MockMode.SINGLE_POINT) {
            this.speedMps = this.defaultSingleSpeedMps;
        }
        this.revision++;
    }

    public synchronized MockSessionSnapshot enterSinglePoint(
            double wgsLng,
            double wgsLat,
            double alt,
            double defaultSpeed
    ) {
        double normalizedSpeed = defaultSpeed >= 0.0 ? defaultSpeed : 0.0;
        this.defaultSingleSpeedMps = normalizedSpeed;

        if (isRouteMode()) {
            onExitRoute(normalizedSpeed);
            this.transitionReason = MockTransitionReason.PREEMPTED_BY_SINGLE_POINT;
        } else if (mode == MockMode.IDLE) {
            this.sessionEpoch++;
            this.speedMps = normalizedSpeed;
            this.bearing = 0f;
            this.transitionReason = MockTransitionReason.USER_START_SINGLE;
        } else {
            this.sessionEpoch++;
            this.speedMps = normalizedSpeed;
            this.bearing = 0f;
            this.transitionReason = MockTransitionReason.USER_TELEPORT_SINGLE;
        }

        this.wgsLng = wgsLng;
        this.wgsLat = wgsLat;
        this.alt = alt;
        this.mode = MockMode.SINGLE_POINT;
        this.revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot startRoute(
            List<RoutePoint> points,
            double speedMps,
            RouteLoopMode loopMode,
            double alt
    ) {
        if (points == null || points.size() < 2) {
            throw new IllegalArgumentException("Route requires at least 2 points");
        }
        this.sessionEpoch++;
        this.alt = alt;
        this.routePoints = Collections.unmodifiableList(new ArrayList<>(points));
        this.routeEngine.start(this.routePoints, speedMps, loopMode);
        this.routeSnapshot = this.routeEngine.getSnapshot();
        this.wgsLng = this.routeSnapshot.getWgsLng();
        this.wgsLat = this.routeSnapshot.getWgsLat();
        this.bearing = this.routeSnapshot.getBearing();
        this.speedMps = this.routeSnapshot.getSpeedMps();
        this.mode = MockMode.ROUTE_RUNNING;
        this.transitionReason = MockTransitionReason.USER_START_ROUTE;
        this.revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot pauseRoute() {
        if (mode != MockMode.ROUTE_RUNNING) {
            return getSnapshot();
        }
        routeEngine.pause();
        routeSnapshot = routeEngine.getSnapshot();
        speedMps = routeSnapshot.getSpeedMps();
        mode = MockMode.ROUTE_PAUSED;
        transitionReason = MockTransitionReason.USER_PAUSE_ROUTE;
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot resumeRoute() {
        if (mode != MockMode.ROUTE_PAUSED) {
            return getSnapshot();
        }
        routeEngine.resume();
        routeSnapshot = routeEngine.getSnapshot();
        speedMps = routeSnapshot.getSpeedMps();
        mode = MockMode.ROUTE_RUNNING;
        transitionReason = MockTransitionReason.USER_RESUME_ROUTE;
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot setRouteSpeed(double speedMps) {
        if (!isRouteMode()) {
            return getSnapshot();
        }
        routeEngine.setSpeed(speedMps);
        routeSnapshot = routeEngine.getSnapshot();
        this.speedMps = routeSnapshot.getSpeedMps();
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot setRouteLoopMode(RouteLoopMode loopMode) {
        if (!isRouteMode() || loopMode == null) {
            return getSnapshot();
        }
        routeEngine.setLoopMode(loopMode);
        routeSnapshot = routeEngine.getSnapshot();
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot applyJoystickDelta(
            double speed,
            double disLng,
            double disLat,
            double bearing
    ) {
        if (isRouteMode() || mode == MockMode.IDLE) {
            return getSnapshot();
        }
        double normalizedSpeed = Math.max(0.0, speed);
        this.speedMps = normalizedSpeed;
        this.defaultSingleSpeedMps = normalizedSpeed;
        double cosLat = Math.cos(Math.abs(this.wgsLat) * Math.PI / 180.0);
        if (Math.abs(cosLat) > 1e-6) {
            this.wgsLng = normalizeLongitude(this.wgsLng + disLng / (111.320 * cosLat));
        }
        this.wgsLat = clampLatitude(this.wgsLat + disLat / 110.574);
        this.bearing = (float) bearing;
        revision++;
        return getSnapshot();
    }

    static double normalizeLongitude(double longitude) {
        if (!Double.isFinite(longitude)) {
            return 0.0;
        }
        double wrapped = longitude % 360.0;
        if (wrapped > 180.0) {
            wrapped -= 360.0;
        } else if (wrapped < -180.0) {
            wrapped += 360.0;
        }
        return wrapped;
    }

    static double clampLatitude(double latitude) {
        if (!Double.isFinite(latitude)) {
            return 0.0;
        }
        return Math.max(-90.0, Math.min(90.0, latitude));
    }

    public synchronized MockSessionSnapshot tick(long deltaMs) {
        if (mode != MockMode.ROUTE_RUNNING) {
            return getSnapshot();
        }
        RouteSnapshot next = routeEngine.step(deltaMs);
        this.routeSnapshot = next;
        this.wgsLng = next.getWgsLng();
        this.wgsLat = next.getWgsLat();
        this.bearing = next.getBearing();
        this.speedMps = next.getSpeedMps();
        if (next.isFinished()) {
            this.mode = MockMode.ROUTE_FINISHED;
            this.transitionReason = MockTransitionReason.ROUTE_FINISHED;
        }
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot stopAll() {
        routeEngine.stop();
        routePoints = Collections.emptyList();
        routeSnapshot = null;
        sessionEpoch++;
        mode = MockMode.IDLE;
        speedMps = 0.0;
        bearing = 0f;
        transitionReason = MockTransitionReason.USER_STOP_ALL;
        revision++;
        return getSnapshot();
    }

    public synchronized MockSessionSnapshot getSnapshot() {
        return new MockSessionSnapshot(
                mode,
                sessionEpoch,
                revision,
                wgsLng,
                wgsLat,
                alt,
                bearing,
                speedMps,
                routeSnapshot,
                routePoints,
                transitionReason
        );
    }

    private void onExitRoute(double resetSpeed) {
        routeEngine.stop();
        routePoints = Collections.emptyList();
        routeSnapshot = null;
        sessionEpoch++;
        speedMps = resetSpeed;
        bearing = 0f;
    }
}
