package com.yingsuo.gogogo;

import android.content.Context;
import android.content.SharedPreferences;

import com.baidu.location.LocationClient;
import com.baidu.mapapi.CoordType;
import com.baidu.mapapi.SDKInitializer;

/**
 * 百度地图/定位 SDK 的唯一初始化入口。
 * 只有用户在欢迎页明确同意协议与隐私政策后才允许初始化；任何使用 SDK 的页面或服务都必须先调用 {@link #ensureInitialized}。
 */
public final class BaiduSdkInitializer {
    private static volatile boolean sInitialized = false;

    private BaiduSdkInitializer() {
    }

    public static boolean hasConsent(Context context) {
        Context app = context.getApplicationContext();
        SharedPreferences sp = app.getSharedPreferences(
                WelcomeActivity.KEY_ACCEPT_AGREEMENT, Context.MODE_PRIVATE);
        return sp.getBoolean(WelcomeActivity.KEY_ACCEPT_AGREEMENT, false)
                && sp.getBoolean(WelcomeActivity.KEY_ACCEPT_PRIVACY, false);
    }

    /**
     * 幂等初始化；未同意协议时不会初始化 SDK 并返回 false。
     */
    public static boolean ensureInitialized(Context context) {
        if (sInitialized) {
            return true;
        }
        Context app = context.getApplicationContext();
        if (!hasConsent(app)) {
            return false;
        }
        synchronized (BaiduSdkInitializer.class) {
            if (sInitialized) {
                return true;
            }
            if (!hasConsent(app)) {
                return false;
            }
            SDKInitializer.setAgreePrivacy(app, true);
            LocationClient.setAgreePrivacy(true);
            SDKInitializer.setApiKey(BuildConfig.MAPS_API_KEY);
            SDKInitializer.initialize(app);
            SDKInitializer.setCoordType(CoordType.BD09LL);
            sInitialized = true;
            return true;
        }
    }
}
