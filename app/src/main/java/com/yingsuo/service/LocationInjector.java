package com.yingsuo.service;

/**
 * 模拟位置注入抽象：仅暴露注册/注入/移除三种副作用，便于服务解耦与 Fake 测试。
 */
public interface LocationInjector {
    String PROVIDER_GPS = "gps";
    String PROVIDER_NETWORK = "network";

    boolean addProvider(String provider);

    boolean injectLocation(
            String provider,
            double wgsLng,
            double wgsLat,
            double alt,
            float bearing,
            double speedMps
    );

    void removeProvider(String provider);
}
