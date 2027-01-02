package com.yingsuo.route;

import com.yingsuo.utils.MapUtils;

public final class RoutePoint {
    private final double bdLng;
    private final double bdLat;
    private final double wgsLng;
    private final double wgsLat;

    private RoutePoint(double bdLng, double bdLat, double wgsLng, double wgsLat) {
        this.bdLng = bdLng;
        this.bdLat = bdLat;
        this.wgsLng = wgsLng;
        this.wgsLat = wgsLat;
    }

    public static RoutePoint fromBd09(double bdLng, double bdLat) {
        double[] wgs = MapUtils.bd2wgs(bdLng, bdLat);
        return new RoutePoint(bdLng, bdLat, wgs[0], wgs[1]);
    }

    public static RoutePoint fromRaw(double bdLng, double bdLat, double wgsLng, double wgsLat) {
        return new RoutePoint(bdLng, bdLat, wgsLng, wgsLat);
    }

    public double getBdLng() {
        return bdLng;
    }

    public double getBdLat() {
        return bdLat;
    }

    public double getWgsLng() {
        return wgsLng;
    }

    public double getWgsLat() {
        return wgsLat;
    }
}
