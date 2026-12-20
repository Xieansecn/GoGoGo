package com.yingsuo.service;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.location.provider.ProviderProperties;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Process;
import android.os.SystemClock;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.preference.PreferenceManager;

import com.elvishew.xlog.XLog;
import com.yingsuo.gogogo.MainActivity;
import com.yingsuo.gogogo.R;
import com.yingsuo.gogogo.RouteActivity;
import com.yingsuo.joystick.JoyStick;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteSnapshot;
import com.yingsuo.utils.CompatUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArraySet;

public class ServiceGo extends Service {
    // 定位相关常量
    public static final double DEFAULT_LAT = 36.667662;
    public static final double DEFAULT_LNG = 117.027707;
    public static final double DEFAULT_ALT = 55.0D;
    public static final float DEFAULT_BEA = 0.0F;
    private static final double DEFAULT_SINGLE_SPEED = 1.2;
    private static final long LOCATION_UPDATE_INTERVAL_MS = 200L;

    private static final int HANDLER_MSG_ID = 0;
    private static final String SERVICE_GO_HANDLER_NAME = "ServiceGoLocation";

    private static volatile boolean sServiceRunning = false;

    // 会话状态机（仅在 mLocHandler 线程内修改，Single Writer）
    private final MockSessionStateMachine mStateMachine = new MockSessionStateMachine(
            DEFAULT_LNG, DEFAULT_LAT, DEFAULT_ALT, DEFAULT_SINGLE_SPEED);
    private volatile MockSessionSnapshot mLatestSnapshot = mStateMachine.getSnapshot();
    private volatile long mLatestEpoch = mLatestSnapshot.getSessionEpoch();
    private double mDefaultSingleSpeed = DEFAULT_SINGLE_SPEED;

    private LocationManager mLocManager;
    private HandlerThread mLocHandlerThread;
    private Handler mLocHandler;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean isStop = false;
    private long mLastTickElapsedMs = 0L;

    // 多观察者注册表
    private final CopyOnWriteArraySet<SessionStateListener> mSessionListeners = new CopyOnWriteArraySet<>();

    // 通知栏消息
    private static final int SERVICE_GO_NOTE_ID = 1;
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW = "ShowJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE = "HideJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE = "ToggleRoutePause";
    private static final String SERVICE_GO_NOTE_CHANNEL_ID = "SERVICE_GO_NOTE";
    private static final String SERVICE_GO_NOTE_CHANNEL_NAME = "SERVICE_GO_NOTE";
    private NoteActionReceiver mActReceiver;
    private NotificationManager mNotificationManager;

    // 摇杆相关
    private JoyStick mJoyStick;

    private final ServiceGoBinder mBinder = new ServiceGoBinder();

    public interface SessionStateListener {
        void onSessionStateChanged(@NonNull MockSessionSnapshot snapshot);
    }

    public static boolean isServiceRunning() {
        return sServiceRunning;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sServiceRunning = true;
        isStop = false;

        mLocManager = (LocationManager) this.getSystemService(Context.LOCATION_SERVICE);

        removeTestProviderNetwork();
        addTestProviderNetwork();

        removeTestProviderGPS();
        addTestProviderGPS();

        initGoLocation();

        initNotification();

        initJoyStick();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (isStop) {
            // 快速停止后立即重启：旧实例尚未销毁时收到新启动命令，恢复服务与摇杆就绪状态
            isStop = false;
            sServiceRunning = true;
            mLatestEpoch++;

            removeTestProviderNetwork();
            addTestProviderNetwork();
            removeTestProviderGPS();
            addTestProviderGPS();

            CompatUtils.startForegroundLocationCompat(this, SERVICE_GO_NOTE_ID, buildNotification(mLatestSnapshot));
            if (mJoyStick == null) {
                initJoyStick();
            } else {
                mJoyStick.show();
            }
            if (mLocHandler != null) {
                mLocHandler.removeMessages(HANDLER_MSG_ID);
                mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
            }
        }

        if (intent != null && intent.hasExtra(MainActivity.LNG_MSG_ID)) {
            final double lng = intent.getDoubleExtra(MainActivity.LNG_MSG_ID, DEFAULT_LNG);
            final double lat = intent.getDoubleExtra(MainActivity.LAT_MSG_ID, DEFAULT_LAT);
            final double alt = intent.getDoubleExtra(MainActivity.ALT_MSG_ID, DEFAULT_ALT);
            postToLocHandler(() -> enterSinglePointInternal(lng, lat, alt));
        }

        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    public void onDestroy() {
        isStop = true;
        sServiceRunning = false;
        mSessionListeners.clear();

        if (mLocHandler != null) {
            mLocHandler.removeCallbacksAndMessages(null);
        }
        if (mLocHandlerThread != null) {
            mLocHandlerThread.quitSafely();
        }
        mMainHandler.removeCallbacksAndMessages(null);

        if (mJoyStick != null) {
            mJoyStick.destroy();
            mJoyStick = null;
        }

        removeTestProviderNetwork();
        removeTestProviderGPS();

        if (mActReceiver != null) {
            try {
                unregisterReceiver(mActReceiver);
            } catch (IllegalArgumentException ignored) {
            }
            mActReceiver = null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);

        super.onDestroy();
    }

    private void postToLocHandler(@NonNull Runnable task) {
        if (mLocHandler != null && !isStop) {
            mLocHandler.post(task);
        }
    }

    private void initNotification() {
        mActReceiver = new NoteActionReceiver();
        IntentFilter filter = new IntentFilter();
        filter.addAction(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW);
        filter.addAction(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE);
        filter.addAction(SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE);
        CompatUtils.registerReceiverCompat(this, mActReceiver, filter, false);

        NotificationChannel mChannel = new NotificationChannel(SERVICE_GO_NOTE_CHANNEL_ID, SERVICE_GO_NOTE_CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT);
        mNotificationManager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        if (mNotificationManager != null) {
            mNotificationManager.createNotificationChannel(mChannel);
        }

        CompatUtils.startForegroundLocationCompat(this, SERVICE_GO_NOTE_ID, buildNotification(mLatestSnapshot));
    }

    private Notification buildNotification(MockSessionSnapshot snapshot) {
        boolean routeMode = snapshot != null && snapshot.isRouteMode();
        RouteSnapshot routeSnapshot = snapshot != null ? snapshot.getRouteSnapshot() : null;

        Intent clickIntent = new Intent(this, routeMode ? RouteActivity.class : MainActivity.class);
        clickIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent clickPI = PendingIntent.getActivity(
                this, 1, clickIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent showIntent = new Intent(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW).setPackage(getPackageName());
        PendingIntent showPendingPI = PendingIntent.getBroadcast(this, 0, showIntent, PendingIntent.FLAG_IMMUTABLE);
        Intent hideIntent = new Intent(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE).setPackage(getPackageName());
        PendingIntent hidePendingPI = PendingIntent.getBroadcast(this, 0, hideIntent, PendingIntent.FLAG_IMMUTABLE);

        String contentText = getResources().getString(R.string.app_service_tips);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, SERVICE_GO_NOTE_CHANNEL_ID)
                .setChannelId(SERVICE_GO_NOTE_CHANNEL_ID)
                .setContentTitle(getResources().getString(R.string.app_name))
                .setContentIntent(clickPI)
                .setOnlyAlertOnce(true)
                .setSmallIcon(R.mipmap.ic_launcher)
                .addAction(new NotificationCompat.Action(null, getResources().getString(R.string.note_show), showPendingPI))
                .addAction(new NotificationCompat.Action(null, getResources().getString(R.string.note_hide), hidePendingPI));

        if (routeMode && routeSnapshot != null) {
            if (routeSnapshot.isFinished()) {
                contentText = getString(R.string.note_route_finished);
            } else if (routeSnapshot.isPaused()) {
                contentText = getString(R.string.note_route_paused);
            } else {
                contentText = String.format(Locale.getDefault(),
                        getString(R.string.note_route_running), routeSnapshot.getSpeedMps());
            }
            if (!routeSnapshot.isFinished()) {
                Intent toggleIntent = new Intent(SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE).setPackage(getPackageName());
                PendingIntent togglePI = PendingIntent.getBroadcast(
                        this, 2, toggleIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                String toggleLabel = getString(routeSnapshot.isPaused() ? R.string.note_resume : R.string.note_pause);
                builder.addAction(new NotificationCompat.Action(null, toggleLabel, togglePI));
            }
        }

        builder.setContentText(contentText);
        return builder.build();
    }

    private void refreshNotification(MockSessionSnapshot snapshot) {
        if (mNotificationManager != null && !isStop) {
            mNotificationManager.notify(SERVICE_GO_NOTE_ID, buildNotification(snapshot));
        }
    }

    private void initJoyStick() {
        mJoyStick = new JoyStick(this);
        mJoyStick.setListener(new JoyStick.JoyStickClickListener() {
            @Override
            public void onMoveInfo(double speed, double disLng, double disLat, double angle) {
                postToLocHandler(() -> {
                    if (isStop) {
                        return;
                    }
                    mDefaultSingleSpeed = Math.max(0.0, speed);
                    MockSessionSnapshot snapshot = mStateMachine.applyJoystickDelta(speed, disLng, disLat, angle);
                    mLatestSnapshot = snapshot;
                    mLatestEpoch = snapshot.getSessionEpoch();
                });
            }

            @Override
            public void onPositionInfo(double lng, double lat, double alt) {
                // 统一走单点命令，轨迹态下触发抢占退出轨迹转单点
                postToLocHandler(() -> enterSinglePointInternal(lng, lat, alt));
            }

            @Override
            public void onSpeedChanged(double speed) {
                postToLocHandler(() -> setSpeedFromJoystickInternal(speed));
            }

            @Override
            public void onRouteTogglePause() {
                postToLocHandler(ServiceGo.this::toggleRoutePauseInternal);
            }
        });
        mJoyStick.show();
    }

    private void initGoLocation() {
        mLocHandlerThread = new HandlerThread(SERVICE_GO_HANDLER_NAME, Process.THREAD_PRIORITY_FOREGROUND);
        mLocHandlerThread.start();
        mLastTickElapsedMs = SystemClock.elapsedRealtime();
        mLocHandler = new Handler(mLocHandlerThread.getLooper()) {
            @Override
            public void handleMessage(@NonNull Message msg) {
                if (isStop) {
                    return;
                }
                long now = SystemClock.elapsedRealtime();
                long deltaMs = Math.max(0L, now - mLastTickElapsedMs);
                mLastTickElapsedMs = now;

                MockSessionSnapshot snapshot = mStateMachine.getSnapshot();
                if (snapshot.getMode() == MockMode.ROUTE_RUNNING) {
                    snapshot = mStateMachine.tick(deltaMs);
                    boolean justFinished = snapshot.getMode() == MockMode.ROUTE_FINISHED;
                    publishSnapshot(snapshot, false, false, false, justFinished);
                }

                if (snapshot.isActive()) {
                    setLocationNetwork(snapshot);
                    setLocationGPS(snapshot);
                }

                if (!isStop) {
                    sendEmptyMessageDelayed(HANDLER_MSG_ID, LOCATION_UPDATE_INTERVAL_MS);
                }
            }
        };

        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void publishSnapshot(
            @NonNull MockSessionSnapshot snapshot,
            boolean exitRoute,
            boolean routeStarted,
            boolean syncSpeed,
            boolean shouldRefreshNotification
    ) {
        mLatestSnapshot = snapshot;
        final long capturedEpoch = snapshot.getSessionEpoch();
        mLatestEpoch = capturedEpoch;

        mMainHandler.post(() -> dispatchSnapshotOnMainThread(
                snapshot, capturedEpoch, exitRoute, routeStarted, syncSpeed, shouldRefreshNotification));
    }

    private void dispatchSnapshotOnMainThread(
            @NonNull MockSessionSnapshot snapshot,
            long capturedEpoch,
            boolean exitRoute,
            boolean routeStarted,
            boolean syncSpeed,
            boolean shouldRefreshNotification
    ) {
        if (capturedEpoch != mLatestEpoch || isStop) {
            return;
        }

        if (snapshot.isRouteMode()) {
            RouteSnapshot routeSnap = snapshot.getRouteSnapshot();
            if (mJoyStick != null && routeSnap != null) {
                if (routeStarted) {
                    mJoyStick.setRouteMode(true, snapshot.getRoutePoints());
                    mJoyStick.syncSpeedSelection(snapshot.getSpeedMps());
                    mJoyStick.show();
                } else if (syncSpeed) {
                    mJoyStick.syncSpeedSelection(snapshot.getSpeedMps());
                }
                mJoyStick.updateRouteState(
                        routeSnap.getWgsLng(),
                        routeSnap.getWgsLat(),
                        snapshot.getAlt(),
                        routeSnap.getBearing(),
                        routeSnap.isRunning()
                );
            }
        } else if (snapshot.getMode() == MockMode.SINGLE_POINT) {
            if (mJoyStick != null) {
                // 切出轨迹转单点时在同一次主线程回调内先退出轨迹态再设置单点位置，避免旧折线闪现
                if (exitRoute || snapshot.getTransitionReason() == MockTransitionReason.PREEMPTED_BY_SINGLE_POINT) {
                    mJoyStick.setRouteMode(false, null);
                }
                mJoyStick.setCurrentPosition(snapshot.getWgsLng(), snapshot.getWgsLat(), snapshot.getAlt());
            }
        }

        if (shouldRefreshNotification) {
            refreshNotification(snapshot);
        }
        notifySessionListeners(snapshot);
    }

    private void notifySessionListeners(@NonNull MockSessionSnapshot snapshot) {
        for (SessionStateListener listener : mSessionListeners) {
            listener.onSessionStateChanged(snapshot);
        }
    }

    private void enterSinglePointInternal(double wgsLng, double wgsLat, double alt) {
        if (isStop) {
            return;
        }
        boolean wasRouteMode = mStateMachine.isRouteMode();
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        MockSessionSnapshot snapshot = mStateMachine.enterSinglePoint(wgsLng, wgsLat, alt, mDefaultSingleSpeed);
        mLastTickElapsedMs = SystemClock.elapsedRealtime();
        publishSnapshot(snapshot, wasRouteMode, false, false, true);
        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void startRouteInternal(List<RoutePoint> points, double speedMps, RouteLoopMode loopMode, double alt) {
        if (isStop) {
            return;
        }
        if (points == null || points.size() < 2) {
            XLog.w("SERVICEGO: startRoute ignored because points < 2");
            return;
        }
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        MockSessionSnapshot snapshot = mStateMachine.startRoute(points, speedMps, loopMode, alt);
        mLastTickElapsedMs = SystemClock.elapsedRealtime();
        publishSnapshot(snapshot, false, true, true, true);
        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void pauseRouteInternal() {
        if (isStop || mStateMachine.getMode() != MockMode.ROUTE_RUNNING) {
            return;
        }
        MockSessionSnapshot snapshot = mStateMachine.pauseRoute();
        publishSnapshot(snapshot, false, false, false, true);
    }

    private void resumeRouteInternal() {
        if (isStop || mStateMachine.getMode() != MockMode.ROUTE_PAUSED) {
            return;
        }
        MockSessionSnapshot snapshot = mStateMachine.resumeRoute();
        mLastTickElapsedMs = SystemClock.elapsedRealtime();
        publishSnapshot(snapshot, false, false, false, true);
    }

    private void toggleRoutePauseInternal() {
        if (isStop) {
            return;
        }
        MockMode currentMode = mStateMachine.getMode();
        if (currentMode == MockMode.ROUTE_PAUSED) {
            resumeRouteInternal();
        } else if (currentMode == MockMode.ROUTE_RUNNING) {
            pauseRouteInternal();
        }
    }

    private void setRouteSpeedInternal(double speedMps) {
        if (isStop || !mStateMachine.isRouteMode()) {
            return;
        }
        saveLastRouteSpeed(speedMps);
        MockSessionSnapshot snapshot = mStateMachine.setRouteSpeed(speedMps);
        publishSnapshot(snapshot, false, false, true, true);
    }

    private void setSpeedFromJoystickInternal(double speedMps) {
        if (isStop) {
            return;
        }
        if (mStateMachine.isRouteMode()) {
            saveLastRouteSpeed(speedMps);
            MockSessionSnapshot snapshot = mStateMachine.setRouteSpeed(speedMps);
            publishSnapshot(snapshot, false, false, false, true);
        } else {
            mDefaultSingleSpeed = Math.max(0.0, speedMps);
            mStateMachine.setDefaultSingleSpeedMps(mDefaultSingleSpeed);
        }
    }

    private void setRouteLoopModeInternal(RouteLoopMode loopMode) {
        if (isStop || !mStateMachine.isRouteMode()) {
            return;
        }
        MockSessionSnapshot snapshot = mStateMachine.setRouteLoopMode(loopMode);
        publishSnapshot(snapshot, false, false, false, false);
    }

    private void stopAllInternal() {
        if (!isStop) {
            return;
        }
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        MockSessionSnapshot idleSnapshot = mStateMachine.stopAll();
        mLatestSnapshot = idleSnapshot;
        final long capturedEpoch = idleSnapshot.getSessionEpoch();
        mLatestEpoch = capturedEpoch;

        mMainHandler.post(() -> {
            if (capturedEpoch != mLatestEpoch || !isStop) {
                return;
            }
            notifySessionListeners(idleSnapshot);
            if (mJoyStick != null) {
                mJoyStick.destroy();
                mJoyStick = null;
            }
            removeTestProviderNetwork();
            removeTestProviderGPS();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
    }

    private void saveLastRouteSpeed(double speedMps) {
        double clamped = Math.max(0.5, Math.min(30.0, speedMps));
        PreferenceManager.getDefaultSharedPreferences(this)
                .edit()
                .putFloat(RouteActivity.PREF_ROUTE_LAST_SPEED, (float) clamped)
                .apply();
    }

    private void removeTestProviderGPS() {
        try {
            if (mLocManager != null && mLocManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false);
                mLocManager.removeTestProvider(LocationManager.GPS_PROVIDER);
            }
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - removeTestProviderGPS");
        }
    }

    // 注意下面临时添加 @SuppressLint("wrongconstant") 以处理 addTestProvider 参数值的 lint 错误
    @SuppressLint("wrongconstant")
    private void addTestProviderGPS() {
        try {
            // 注意，由于 android api 问题，下面的参数会提示错误(以下参数是通过相关API获取的真实GPS参数，不是随便写的)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mLocManager.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false,
                        false, true, true, true, ProviderProperties.POWER_USAGE_HIGH, ProviderProperties.ACCURACY_FINE);
            } else {
                mLocManager.addTestProvider(LocationManager.GPS_PROVIDER, false, true, false,
                        false, true, true, true, Criteria.POWER_HIGH, Criteria.ACCURACY_FINE);
            }
            if (!mLocManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true);
            }
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - addTestProviderGPS");
        }
    }

    private void setLocationGPS(@NonNull MockSessionSnapshot snapshot) {
        try {
            // 尽可能模拟真实的 GPS 数据
            Location loc = new Location(LocationManager.GPS_PROVIDER);
            loc.setAccuracy(Criteria.ACCURACY_FINE);    // 设定此位置的估计水平精度，以米为单位。
            loc.setAltitude(snapshot.getAlt());         // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(snapshot.getBearing());      // 方向（度）
            loc.setLatitude(snapshot.getWgsLat());      // 纬度（度）
            loc.setLongitude(snapshot.getWgsLng());     // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed((float) snapshot.getSpeedMps());
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
            Bundle bundle = new Bundle();
            bundle.putInt("satellites", 7);
            loc.setExtras(bundle);

            mLocManager.setTestProviderLocation(LocationManager.GPS_PROVIDER, loc);
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - setLocationGPS");
        }
    }

    private void removeTestProviderNetwork() {
        try {
            if (mLocManager != null && mLocManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.NETWORK_PROVIDER, false);
                mLocManager.removeTestProvider(LocationManager.NETWORK_PROVIDER);
            }
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - removeTestProviderNetwork");
        }
    }

    // 注意下面临时添加 @SuppressLint("wrongconstant") 以处理 addTestProvider 参数值的 lint 错误
    @SuppressLint("wrongconstant")
    private void addTestProviderNetwork() {
        try {
            // 注意，由于 android api 问题，下面的参数会提示错误(以下参数是通过相关API获取的真实NETWORK参数，不是随便写的)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                mLocManager.addTestProvider(LocationManager.NETWORK_PROVIDER, true, false,
                        true, true, true, true,
                        true, ProviderProperties.POWER_USAGE_LOW, ProviderProperties.ACCURACY_COARSE);
            } else {
                mLocManager.addTestProvider(LocationManager.NETWORK_PROVIDER, true, false,
                        true, true, true, true,
                        true, Criteria.POWER_LOW, Criteria.ACCURACY_COARSE);
            }
            if (!mLocManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                mLocManager.setTestProviderEnabled(LocationManager.NETWORK_PROVIDER, true);
            }
        } catch (SecurityException e) {
            XLog.e("SERVICEGO: ERROR - addTestProviderNetwork");
        }
    }

    private void setLocationNetwork(@NonNull MockSessionSnapshot snapshot) {
        try {
            // 尽可能模拟真实的 NETWORK 数据
            Location loc = new Location(LocationManager.NETWORK_PROVIDER);
            loc.setAccuracy(Criteria.ACCURACY_COARSE);  // 设定此位置的估计水平精度，以米为单位。
            loc.setAltitude(snapshot.getAlt());         // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(snapshot.getBearing());      // 方向（度）
            loc.setLatitude(snapshot.getWgsLat());      // 纬度（度）
            loc.setLongitude(snapshot.getWgsLng());     // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed((float) snapshot.getSpeedMps());
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());

            mLocManager.setTestProviderLocation(LocationManager.NETWORK_PROVIDER, loc);
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - setLocationNetwork");
        }
    }

    public class NoteActionReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isStop || intent == null) {
                return;
            }
            String action = intent.getAction();
            if (action != null) {
                if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW)) {
                    if (mJoyStick != null) {
                        mJoyStick.show();
                    }
                } else if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE)) {
                    if (mJoyStick != null) {
                        mJoyStick.hide();
                    }
                } else if (action.equals(SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE)) {
                    postToLocHandler(ServiceGo.this::toggleRoutePauseInternal);
                }
            }
        }
    }

    public class ServiceGoBinder extends Binder {
        public void addSessionListener(@NonNull SessionStateListener listener) {
            mSessionListeners.add(listener);
            final MockSessionSnapshot current = mLatestSnapshot;
            if (current != null) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    listener.onSessionStateChanged(current);
                } else {
                    final long capturedEpoch = current.getSessionEpoch();
                    mMainHandler.post(() -> {
                        if (capturedEpoch == mLatestEpoch && mSessionListeners.contains(listener)) {
                            listener.onSessionStateChanged(current);
                        }
                    });
                }
            }
        }

        public void removeSessionListener(@NonNull SessionStateListener listener) {
            mSessionListeners.remove(listener);
        }

        public MockSessionSnapshot getSessionSnapshot() {
            return mLatestSnapshot;
        }

        public void setPosition(double wgsLng, double wgsLat, double alt) {
            postToLocHandler(() -> enterSinglePointInternal(wgsLng, wgsLat, alt));
        }

        public void startRoute(List<RoutePoint> points, double speedMps, RouteLoopMode loopMode, double alt) {
            final List<RoutePoint> copy = points == null
                    ? Collections.emptyList()
                    : new ArrayList<>(points);
            postToLocHandler(() -> startRouteInternal(copy, speedMps, loopMode, alt));
        }

        public void pauseRoute() {
            postToLocHandler(ServiceGo.this::pauseRouteInternal);
        }

        public void resumeRoute() {
            postToLocHandler(ServiceGo.this::resumeRouteInternal);
        }

        public void setRouteSpeed(double speedMps) {
            postToLocHandler(() -> setRouteSpeedInternal(speedMps));
        }

        public void setRouteLoopMode(RouteLoopMode loopMode) {
            postToLocHandler(() -> setRouteLoopModeInternal(loopMode));
        }

        public void stopSimulation() {
            isStop = true;
            sServiceRunning = false;
            if (mLocHandler != null) {
                mLocHandler.post(ServiceGo.this::stopAllInternal);
            } else {
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }

        public boolean isRouteMode() {
            MockSessionSnapshot current = mLatestSnapshot;
            return current != null && current.isRouteMode();
        }

        public RouteSnapshot getRouteSnapshot() {
            MockSessionSnapshot current = mLatestSnapshot;
            return current != null ? current.getRouteSnapshot() : null;
        }

        public List<RoutePoint> getRoutePoints() {
            MockSessionSnapshot current = mLatestSnapshot;
            return current != null ? current.getRoutePoints() : Collections.emptyList();
        }
    }
}
