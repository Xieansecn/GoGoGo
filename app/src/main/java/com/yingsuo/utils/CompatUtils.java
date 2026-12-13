package com.yingsuo.utils;

import android.Manifest;
import android.app.Notification;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 集中处理 Android 系统版本差异的兼容工具类。
 */
public final class CompatUtils {
    private CompatUtils() {
    }

    /**
     * 兼容 Android 13/14 动态广播注册，显式声明是否允许外部应用发送广播。
     */
    public static void registerReceiverCompat(
            @NonNull Context context,
            @NonNull BroadcastReceiver receiver,
            @NonNull IntentFilter filter,
            boolean exported
    ) {
        int flags = exported ? ContextCompat.RECEIVER_EXPORTED : ContextCompat.RECEIVER_NOT_EXPORTED;
        ContextCompat.registerReceiver(context, receiver, filter, flags);
    }

    /**
     * 兼容启动定位类型前台服务。
     */
    public static void startForegroundLocationCompat(
            @NonNull Service service,
            int notificationId,
            @NonNull Notification notification
    ) {
        int foregroundServiceType = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            foregroundServiceType = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        }
        ServiceCompat.startForeground(service, notificationId, notification, foregroundServiceType);
    }

    /**
     * 返回应用正常运行所必需的运行时权限列表。
     */
    @NonNull
    public static List<String> getRequiredRuntimePermissions(int sdkInt) {
        List<String> permissions = new ArrayList<>(2);
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        return Collections.unmodifiableList(permissions);
    }

    /**
     * 返回按系统版本区分的可选/建议运行时权限列表。
     */
    @NonNull
    public static List<String> getOptionalRuntimePermissions(int sdkInt) {
        List<String> permissions = new ArrayList<>(2);
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        permissions.add(Manifest.permission.READ_PHONE_STATE);
        return Collections.unmodifiableList(permissions);
    }

    /**
     * 检查是否至少已授予一项定位权限（用于启动 location 前台服务前校验）。
     */
    public static boolean hasLocationPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * 检查是否已授予全部必需的运行时权限。
     */
    public static boolean hasAllRequiredPermissions(@NonNull Context context) {
        for (String permission : getRequiredRuntimePermissions(Build.VERSION.SDK_INT)) {
            if (ContextCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    /**
     * 检查是否已授予指定运行时权限。
     */
    public static boolean hasPermission(@NonNull Context context, @NonNull String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }
}
