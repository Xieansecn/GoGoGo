package com.yingsuo.route;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RouteEngine {
    private static final double EARTH_RADIUS_METERS = 6371000.0;
    private static final double EPSILON_METERS = 1e-4;
    /** 轨迹速度上下限：领域层唯一权威定义，状态机、持久化与 UI 共用。 */
    public static final double MIN_SPEED_MPS = 0.5;
    public static final double MAX_SPEED_MPS = 30.0;

    private final List<RoutePoint> points = new ArrayList<>();
    private final List<Double> segmentDistances = new ArrayList<>();
    private double totalOpenDistanceMeters = 0.0;
    private double closingSegmentDistanceMeters = 0.0;

    private boolean active = false;
    private boolean paused = false;
    private boolean finished = false;
    private double speedMps = 1.2;
    private RouteLoopMode loopMode = RouteLoopMode.PING_PONG;

    private int currentSegmentIndex = 0;
    private double segmentProgressRatio = 0.0;
    private boolean forward = true;
    private int lapCount = 0;
    private float currentBearing = 0f;

    public static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);

        double sinHalfLat = Math.sin(dLat / 2.0);
        double sinHalfLng = Math.sin(dLng / 2.0);
        double a = sinHalfLat * sinHalfLat
                + Math.cos(rLat1) * Math.cos(rLat2) * sinHalfLng * sinHalfLng;
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_METERS * c;
    }

    public static float bearingDegrees(double lat1, double lng1, double lat2, double lng2) {
        if (Math.abs(lat1 - lat2) < 1e-12 && Math.abs(lng1 - lng2) < 1e-12) {
            return 0f;
        }
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);
        double dLng = Math.toRadians(lng2 - lng1);

        double y = Math.sin(dLng) * Math.cos(rLat2);
        double x = Math.cos(rLat1) * Math.sin(rLat2)
                - Math.sin(rLat1) * Math.cos(rLat2) * Math.cos(dLng);
        double deg = Math.toDegrees(Math.atan2(y, x));
        double normalized = (deg + 360.0) % 360.0;
        return (float) normalized;
    }

    public static double totalDistanceMeters(List<RoutePoint> routePoints) {
        if (routePoints == null || routePoints.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (int i = 0; i < routePoints.size() - 1; i++) {
            RoutePoint a = routePoints.get(i);
            RoutePoint b = routePoints.get(i + 1);
            total += distanceMeters(a.getWgsLat(), a.getWgsLng(), b.getWgsLat(), b.getWgsLng());
        }
        return total;
    }

    public synchronized void start(List<RoutePoint> routePoints, double initialSpeedMps, RouteLoopMode mode) {
        if (routePoints == null || routePoints.size() < 2) {
            throw new IllegalArgumentException("Route requires at least 2 points");
        }
        points.clear();
        points.addAll(routePoints);
        segmentDistances.clear();
        totalOpenDistanceMeters = 0.0;
        for (int i = 0; i < points.size() - 1; i++) {
            RoutePoint a = points.get(i);
            RoutePoint b = points.get(i + 1);
            double d = distanceMeters(a.getWgsLat(), a.getWgsLng(), b.getWgsLat(), b.getWgsLng());
            segmentDistances.add(d);
            totalOpenDistanceMeters += d;
        }
        RoutePoint last = points.get(points.size() - 1);
        RoutePoint first = points.get(0);
        closingSegmentDistanceMeters = distanceMeters(
                last.getWgsLat(), last.getWgsLng(), first.getWgsLat(), first.getWgsLng());

        this.speedMps = normalizeSpeedMps(initialSpeedMps);
        this.loopMode = mode != null ? mode : RouteLoopMode.PING_PONG;
        this.active = true;
        this.paused = false;
        this.finished = false;
        this.currentSegmentIndex = 0;
        this.segmentProgressRatio = 0.0;
        this.forward = true;
        this.lapCount = 0;
        this.currentBearing = computeSegmentBearing(0, true);
    }

    public synchronized void pause() {
        if (active && !finished) {
            paused = true;
        }
    }

    public synchronized void resume() {
        if (active && !finished) {
            paused = false;
        }
    }

    public synchronized void stop() {
        active = false;
        paused = false;
        finished = false;
        points.clear();
        segmentDistances.clear();
        totalOpenDistanceMeters = 0.0;
        closingSegmentDistanceMeters = 0.0;
        currentSegmentIndex = 0;
        segmentProgressRatio = 0.0;
        forward = true;
        lapCount = 0;
        currentBearing = 0f;
    }

    public static double normalizeSpeedMps(double speedMps) {
        if (!Double.isFinite(speedMps)) {
            return MIN_SPEED_MPS;
        }
        return Math.max(MIN_SPEED_MPS, Math.min(MAX_SPEED_MPS, speedMps));
    }

    public synchronized void setSpeed(double newSpeedMps) {
        this.speedMps = normalizeSpeedMps(newSpeedMps);
    }

    public synchronized void setLoopMode(RouteLoopMode newMode) {
        if (newMode == null) {
            return;
        }
        this.loopMode = newMode;
        if (newMode != RouteLoopMode.LOOP && currentSegmentIndex >= segmentDistances.size()) {
            currentSegmentIndex = Math.max(0, segmentDistances.size() - 1);
            segmentProgressRatio = 1.0;
            forward = true;
        }
    }

    public synchronized boolean isActive() {
        return active;
    }

    public synchronized List<RoutePoint> getPoints() {
        return Collections.unmodifiableList(new ArrayList<>(points));
    }

    public synchronized RouteSnapshot step(long deltaMillis) {
        if (!active || points.size() < 2) {
            return buildIdleSnapshot();
        }
        if (paused || finished || deltaMillis <= 0) {
            return getSnapshot();
        }

        double remainingMove = speedMps * (deltaMillis / 1000.0);
        int safetyCounter = 0;
        int maxIterations = Math.max(100, points.size() * 20);

        while (remainingMove > EPSILON_METERS && !finished && safetyCounter++ < maxIterations) {
            double segLen = getSegmentDistance(currentSegmentIndex);
            if (segLen <= EPSILON_METERS) {
                advanceToNextSegment();
                continue;
            }

            double remainingInSegment = segLen * (1.0 - segmentProgressRatio);
            if (remainingMove < remainingInSegment - EPSILON_METERS) {
                segmentProgressRatio += remainingMove / segLen;
                currentBearing = computeSegmentBearing(currentSegmentIndex, forward);
                remainingMove = 0.0;
            } else {
                remainingMove -= remainingInSegment;
                currentBearing = computeSegmentBearing(currentSegmentIndex, forward);
                advanceToNextSegment();
            }
        }

        return getSnapshot();
    }

    private void advanceToNextSegment() {
        int openSegCount = segmentDistances.size();
        if (forward) {
            if (currentSegmentIndex < openSegCount - 1) {
                currentSegmentIndex++;
                segmentProgressRatio = 0.0;
                return;
            }

            if (loopMode == RouteLoopMode.ONCE) {
                if (currentSegmentIndex == openSegCount - 1) {
                    segmentProgressRatio = 1.0;
                    finished = true;
                    lapCount = 1;
                }
                return;
            }

            if (loopMode == RouteLoopMode.PING_PONG) {
                forward = false;
                segmentProgressRatio = 0.0;
                return;
            }

            if (currentSegmentIndex == openSegCount - 1) {
                if (closingSegmentDistanceMeters > EPSILON_METERS) {
                    currentSegmentIndex = openSegCount;
                    segmentProgressRatio = 0.0;
                } else {
                    lapCount++;
                    currentSegmentIndex = 0;
                    segmentProgressRatio = 0.0;
                }
            } else {
                lapCount++;
                currentSegmentIndex = 0;
                segmentProgressRatio = 0.0;
            }
        } else {
            if (currentSegmentIndex > 0) {
                currentSegmentIndex--;
                segmentProgressRatio = 0.0;
            } else {
                lapCount++;
                if (loopMode == RouteLoopMode.PING_PONG) {
                    forward = true;
                    segmentProgressRatio = 0.0;
                } else if (loopMode == RouteLoopMode.ONCE) {
                    segmentProgressRatio = 1.0;
                    finished = true;
                } else {
                    forward = true;
                    segmentProgressRatio = 0.0;
                }
            }
        }
    }

    public synchronized RouteSnapshot getSnapshot() {
        if (!active || points.size() < 2) {
            return buildIdleSnapshot();
        }
        RoutePoint start = getSegmentStartPoint(currentSegmentIndex, forward);
        RoutePoint end = getSegmentEndPoint(currentSegmentIndex, forward);
        double ratio = Math.max(0.0, Math.min(1.0, segmentProgressRatio));

        double wgsLng = start.getWgsLng() + (end.getWgsLng() - start.getWgsLng()) * ratio;
        double wgsLat = start.getWgsLat() + (end.getWgsLat() - start.getWgsLat()) * ratio;
        double bdLng = start.getBdLng() + (end.getBdLng() - start.getBdLng()) * ratio;
        double bdLat = start.getBdLat() + (end.getBdLat() - start.getBdLat()) * ratio;

        double total = getEffectiveTotalDistance();
        double traveled = computeTraveledDistance(ratio);
        float progress = total > EPSILON_METERS
                ? (float) Math.max(0.0, Math.min(1.0, traveled / total))
                : (finished ? 1.0f : 0.0f);
        float positionFractionFromOrigin = forward ? progress : Math.max(0.0f, 1.0f - progress);

        boolean isRunningNow = active && !paused && !finished;
        double effectiveSpeed = isRunningNow ? speedMps : 0.0;

        return new RouteSnapshot(
                isRunningNow,
                paused,
                finished,
                wgsLng,
                wgsLat,
                bdLng,
                bdLat,
                currentBearing,
                effectiveSpeed,
                loopMode,
                traveled,
                total,
                progress,
                positionFractionFromOrigin,
                lapCount,
                currentSegmentIndex,
                forward
        );
    }

    private RouteSnapshot buildIdleSnapshot() {
        return new RouteSnapshot(
                false, false, false,
                0.0, 0.0, 0.0, 0.0,
                0f, 0.0, loopMode,
                0.0, 0.0, 0f,
                0f,
                0, 0, true
        );
    }

    private double getEffectiveTotalDistance() {
        if (loopMode == RouteLoopMode.LOOP) {
            return totalOpenDistanceMeters + closingSegmentDistanceMeters;
        }
        return totalOpenDistanceMeters;
    }

    private double computeTraveledDistance(double ratio) {
        if (forward) {
            double dist = 0.0;
            for (int i = 0; i < currentSegmentIndex && i < segmentDistances.size(); i++) {
                dist += segmentDistances.get(i);
            }
            dist += getSegmentDistance(currentSegmentIndex) * ratio;
            return dist;
        } else {
            double remainingToOrigin = 0.0;
            for (int i = 0; i < currentSegmentIndex; i++) {
                remainingToOrigin += segmentDistances.get(i);
            }
            remainingToOrigin += getSegmentDistance(currentSegmentIndex) * (1.0 - ratio);
            return Math.max(0.0, totalOpenDistanceMeters - remainingToOrigin);
        }
    }

    private double getSegmentDistance(int segIndex) {
        if (segIndex >= 0 && segIndex < segmentDistances.size()) {
            return segmentDistances.get(segIndex);
        }
        if (segIndex == segmentDistances.size()) {
            return closingSegmentDistanceMeters;
        }
        return 0.0;
    }

    private RoutePoint getSegmentStartPoint(int segIndex, boolean isForward) {
        if (segIndex == segmentDistances.size()) {
            return points.get(points.size() - 1);
        }
        return isForward ? points.get(segIndex) : points.get(segIndex + 1);
    }

    private RoutePoint getSegmentEndPoint(int segIndex, boolean isForward) {
        if (segIndex == segmentDistances.size()) {
            return points.get(0);
        }
        return isForward ? points.get(segIndex + 1) : points.get(segIndex);
    }

    private float computeSegmentBearing(int segIndex, boolean isForward) {
        RoutePoint start = getSegmentStartPoint(segIndex, isForward);
        RoutePoint end = getSegmentEndPoint(segIndex, isForward);
        double dist = distanceMeters(start.getWgsLat(), start.getWgsLng(), end.getWgsLat(), end.getWgsLng());
        if (dist <= EPSILON_METERS) {
            return currentBearing;
        }
        return bearingDegrees(start.getWgsLat(), start.getWgsLng(), end.getWgsLat(), end.getWgsLng());
    }
}
