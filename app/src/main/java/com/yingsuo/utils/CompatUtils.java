package com.yingsuo.utils;

import android.Manifest;
import android.app.AppOpsManager;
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

public final class CompatUtils {
    private CompatUtils() {
    }

    public static void registerReceiverCompat(
            @NonNull Context context,
            @NonNull BroadcastReceiver receiver,
            @NonNull IntentFilter filter,
            boolean exported
    ) {
        int flags = exported ? ContextCompat.RECEIVER_EXPORTED : ContextCompat.RECEIVER_NOT_EXPORTED;
        ContextCompat.registerReceiver(context, receiver, filter, flags);
    }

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

    @NonNull
    public static List<String> getRequiredRuntimePermissions(int sdkInt) {
        List<String> permissions = new ArrayList<>(2);
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        return Collections.unmodifiableList(permissions);
    }

    @NonNull
    public static List<String> getOptionalRuntimePermissions(int sdkInt) {
        // R15：READ_EXTERNAL_STORAGE / READ_PHONE_STATE 与当前核心功能无对应运行时需求，不再启动时批量申请
        List<String> permissions = new ArrayList<>(1);
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        return Collections.unmodifiableList(permissions);
    }

    public static boolean hasLocationPermission(@NonNull Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean hasAllRequiredPermissions(@NonNull Context context) {
        // D7：允许粗略位置进入主要功能，FINE/COARSE 任一授予即满足定位权限
        return hasLocationPermission(context);
    }

    public static boolean hasPermission(@NonNull Context context, @NonNull String permission) {
        return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * 只读检查本应用是否被选为“模拟位置信息应用”，不增删任何 LocationManager 测试 Provider。
     */
    public static boolean isMockLocationAllowed(@NonNull Context context) {
        try {
            AppOpsManager appOps = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
            if (appOps == null) {
                return false;
            }
            int mode = appOps.checkOpNoThrow(AppOpsManager.OPSTR_MOCK_LOCATION,
                    android.os.Process.myUid(), context.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }
}
