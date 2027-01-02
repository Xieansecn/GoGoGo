package com.yingsuo.service;

/**
 * 摇杆运动向量到单次 tick 位移的纯 Java 换算，供 ServiceGo 的 200ms tick 统一推进位置。
 */
public final class JoystickMotion {
    private JoystickMotion() {
    }

    /** 返回 {disLng, disLat}（单位：度），方向向量范围由摇杆给出（约为 -1..1）。 */
    public static double[] computeDelta(double speedMps, double dirLng, double dirLat, long deltaMs) {
        if (deltaMs <= 0 || !(speedMps > 0.0) || !Double.isFinite(speedMps)) {
            return new double[]{0.0, 0.0};
        }
        if (!Double.isFinite(dirLng) || !Double.isFinite(dirLat)) {
            return new double[]{0.0, 0.0};
        }
        double seconds = deltaMs / 1000.0;
        return new double[]{
                speedMps * seconds * dirLng / 1000.0,
                speedMps * seconds * dirLat / 1000.0
        };
    }
}
