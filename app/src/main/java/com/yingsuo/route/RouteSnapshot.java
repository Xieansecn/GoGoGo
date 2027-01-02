package com.yingsuo.route;

public final class RouteSnapshot {
    private final boolean running;
    private final boolean paused;
    private final boolean finished;
    private final double wgsLng;
    private final double wgsLat;
    private final double bdLng;
    private final double bdLat;
    private final float bearing;
    private final double speedMps;
    private final RouteLoopMode loopMode;
    private final double traveledMeters;
    private final double totalMeters;
    private final float progress;
    private final float positionFractionFromOrigin;
    private final int lapCount;
    private final int currentSegmentIndex;
    private final boolean forward;

    public RouteSnapshot(
            boolean running,
            boolean paused,
            boolean finished,
            double wgsLng,
            double wgsLat,
            double bdLng,
            double bdLat,
            float bearing,
            double speedMps,
            RouteLoopMode loopMode,
            double traveledMeters,
            double totalMeters,
            float progress,
            float positionFractionFromOrigin,
            int lapCount,
            int currentSegmentIndex,
            boolean forward
    ) {
        this.running = running;
        this.paused = paused;
        this.finished = finished;
        this.wgsLng = wgsLng;
        this.wgsLat = wgsLat;
        this.bdLng = bdLng;
        this.bdLat = bdLat;
        this.bearing = bearing;
        this.speedMps = speedMps;
        this.loopMode = loopMode;
        this.traveledMeters = traveledMeters;
        this.totalMeters = totalMeters;
        this.progress = progress;
        this.positionFractionFromOrigin = positionFractionFromOrigin;
        this.lapCount = lapCount;
        this.currentSegmentIndex = currentSegmentIndex;
        this.forward = forward;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isFinished() {
        return finished;
    }

    public double getWgsLng() {
        return wgsLng;
    }

    public double getWgsLat() {
        return wgsLat;
    }

    public double getBdLng() {
        return bdLng;
    }

    public double getBdLat() {
        return bdLat;
    }

    public float getBearing() {
        return bearing;
    }

    public double getSpeedMps() {
        return speedMps;
    }

    public RouteLoopMode getLoopMode() {
        return loopMode;
    }

    public double getTraveledMeters() {
        return traveledMeters;
    }

    public double getTotalMeters() {
        return totalMeters;
    }

    /** 当前这一程（去程或返程）已完成比例。 */
    public float getProgress() {
        return progress;
    }

    /** 当前这一程已完成比例（progress 的显式命名别名）。 */
    public float getLegProgress() {
        return progress;
    }

    /** 当前位置距起点占全程的比例：去程等于 legProgress，返程为 1 - legProgress。 */
    public float getPositionFractionFromOrigin() {
        return positionFractionFromOrigin;
    }

    public int getLapCount() {
        return lapCount;
    }

    public int getCurrentSegmentIndex() {
        return currentSegmentIndex;
    }

    public boolean isForward() {
        return forward;
    }
}
