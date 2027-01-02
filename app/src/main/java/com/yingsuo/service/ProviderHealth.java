package com.yingsuo.service;

/**
 * Provider 健康状态（D6）：GPS/Network 任一成功为 DEGRADED，全部失败为 FAILED，两者都成功为 HEALTHY。
 */
public final class ProviderHealth {
    public enum Status {
        HEALTHY,
        DEGRADED,
        FAILED
    }

    private boolean gpsOk = false;
    private boolean networkOk = false;

    public synchronized void record(boolean gpsSuccess, boolean networkSuccess) {
        this.gpsOk = gpsSuccess;
        this.networkOk = networkSuccess;
    }

    public synchronized void recordGps(boolean ok) {
        this.gpsOk = ok;
    }

    public synchronized void recordNetwork(boolean ok) {
        this.networkOk = ok;
    }

    public synchronized boolean register(LocationInjector injector, String provider) {
        boolean ok = false;
        try {
            ok = injector != null && injector.addProvider(provider);
        } catch (RuntimeException ignored) {
            ok = false;
        }
        if (LocationInjector.PROVIDER_GPS.equals(provider)) {
            gpsOk = ok;
        } else if (LocationInjector.PROVIDER_NETWORK.equals(provider)) {
            networkOk = ok;
        }
        return ok;
    }

    public synchronized boolean inject(LocationInjector injector, String provider,
                                       double wgsLng, double wgsLat, double alt,
                                       float bearing, double speedMps) {
        boolean ok = false;
        try {
            ok = injector != null && injector.injectLocation(provider, wgsLng, wgsLat, alt, bearing, speedMps);
        } catch (RuntimeException ignored) {
            ok = false;
        }
        if (LocationInjector.PROVIDER_GPS.equals(provider)) {
            gpsOk = ok;
        } else if (LocationInjector.PROVIDER_NETWORK.equals(provider)) {
            networkOk = ok;
        }
        return ok;
    }

    public synchronized boolean isGpsOk() {
        return gpsOk;
    }

    public synchronized boolean isNetworkOk() {
        return networkOk;
    }

    public synchronized Status getStatus() {
        if (gpsOk && networkOk) {
            return Status.HEALTHY;
        }
        if (gpsOk || networkOk) {
            return Status.DEGRADED;
        }
        return Status.FAILED;
    }
}
