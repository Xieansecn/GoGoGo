package com.yingsuo.service;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ProviderHealthTest {

    @Test
    public void initialStatusIsFailed() {
        ProviderHealth health = new ProviderHealth();
        assertEquals(ProviderHealth.Status.FAILED, health.getStatus());
        assertEquals(false, health.isGpsOk());
        assertEquals(false, health.isNetworkOk());
    }

    @Test
    public void singleProviderSuccessIsDegraded() {
        ProviderHealth health = new ProviderHealth();
        health.recordGps(true);
        assertEquals(ProviderHealth.Status.DEGRADED, health.getStatus());
        health.recordGps(false);
        health.recordNetwork(true);
        assertEquals(ProviderHealth.Status.DEGRADED, health.getStatus());
    }

    @Test
    public void bothProvidersDecideHealthyOrFailed() {
        ProviderHealth health = new ProviderHealth();
        health.record(true, true);
        assertEquals(ProviderHealth.Status.HEALTHY, health.getStatus());

        health.recordNetwork(false);
        assertEquals(ProviderHealth.Status.DEGRADED, health.getStatus());

        health.record(false, false);
        assertEquals(ProviderHealth.Status.FAILED, health.getStatus());
    }

    @Test
    public void fakeInjectorSecurityExceptionMarksProviderFailedWithoutThrowing() {
        LocationInjector fake = new LocationInjector() {
            @Override
            public boolean addProvider(String provider) {
                if (PROVIDER_GPS.equals(provider)) {
                    throw new SecurityException("mock permission denied");
                }
                return PROVIDER_NETWORK.equals(provider);
            }

            @Override
            public boolean injectLocation(String provider, double wgsLng, double wgsLat,
                                          double alt, float bearing, double speedMps) {
                return PROVIDER_GPS.equals(provider);
            }

            @Override
            public void removeProvider(String provider) {
            }
        };
        ProviderHealth health = new ProviderHealth();
        boolean gpsRegistered = health.register(fake, LocationInjector.PROVIDER_GPS);
        boolean netRegistered = health.register(fake, LocationInjector.PROVIDER_NETWORK);
        assertEquals(false, gpsRegistered);
        assertEquals(true, netRegistered);
        assertEquals(ProviderHealth.Status.DEGRADED, health.getStatus());

        boolean gpsInjected = health.inject(fake, LocationInjector.PROVIDER_GPS, 116.4, 39.9, 50, 0f, 1.0);
        boolean netInjected = health.inject(fake, LocationInjector.PROVIDER_NETWORK, 116.4, 39.9, 50, 0f, 1.0);
        assertEquals(true, gpsInjected);
        assertEquals(false, netInjected);
        assertEquals(ProviderHealth.Status.DEGRADED, health.getStatus());
    }
}
