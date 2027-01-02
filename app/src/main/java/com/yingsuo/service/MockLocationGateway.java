package com.yingsuo.service;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * LocationManager 测试 Provider 的唯一拥有者：所有异常收敛为布尔结果，移除动作不依赖 isProviderEnabled。
 */
public class MockLocationGateway implements LocationInjector {
    private final LocationManager mLocationManager;

    public MockLocationGateway(Context context) {
        mLocationManager = (LocationManager) context.getApplicationContext()
                .getSystemService(Context.LOCATION_SERVICE);
    }

    @SuppressLint("wrongconstant")
    @Override
    public boolean addProvider(String provider) {
        if (mLocationManager == null || provider == null) {
            return false;
        }
        try {
            boolean network = PROVIDER_NETWORK.equals(provider);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (network) {
                    mLocationManager.addTestProvider(provider, true, false, true, true, true, true, true,
                            ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_COARSE);
                } else {
                    mLocationManager.addTestProvider(provider, false, true, false, false, true, true, true,
                            ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE);
                }
            } else {
                if (network) {
                    mLocationManager.addTestProvider(provider, true, false, true, true, true, true, true,
                            Criteria.POWER_LOW, Criteria.ACCURACY_COARSE);
                } else {
                    mLocationManager.addTestProvider(provider, false, true, false, false, true, true, true,
                            Criteria.POWER_HIGH, Criteria.ACCURACY_FINE);
                }
            }
            if (!mLocationManager.isProviderEnabled(provider)) {
                mLocationManager.setTestProviderEnabled(provider, true);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public boolean injectLocation(
            String provider,
            double wgsLng,
            double wgsLat,
            double alt,
            float bearing,
            double speedMps
    ) {
        if (mLocationManager == null || provider == null) {
            return false;
        }
        try {
            boolean network = PROVIDER_NETWORK.equals(provider);
            Location loc = new Location(provider);
            loc.setAccuracy(network ? Criteria.ACCURACY_COARSE : Criteria.ACCURACY_FINE);
            loc.setAltitude(alt);
            loc.setBearing(bearing);
            loc.setLatitude(wgsLat);
            loc.setLongitude(wgsLng);
            loc.setTime(System.currentTimeMillis());
            loc.setSpeed((float) speedMps);
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            if (!network) {
                Bundle bundle = new Bundle();
                bundle.putInt("satellites", 7);
                loc.setExtras(bundle);
            }
            mLocationManager.setTestProviderLocation(provider, loc);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    public void removeProvider(String provider) {
        if (mLocationManager == null || provider == null) {
            return;
        }
        try {
            // 不依赖 isProviderEnabled：即使 provider 已被系统禁用，也要清除自有测试 Provider
            mLocationManager.setTestProviderEnabled(provider, false);
            mLocationManager.removeTestProvider(provider);
        } catch (Exception ignored) {
        }
    }
}
