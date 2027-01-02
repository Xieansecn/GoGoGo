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
import com.yingsuo.gogogo.BaiduSdkInitializer;
import com.yingsuo.gogogo.MainActivity;
import com.yingsuo.gogogo.R;
import com.yingsuo.gogogo.RouteActivity;
import com.yingsuo.joystick.JoyStick;
import com.yingsuo.route.RouteEngine;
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
    public static final double DEFAULT_LAT = 36.667662;
    public static final double DEFAULT_LNG = 117.027707;
    public static final double DEFAULT_ALT = 55.0D;
    public static final float DEFAULT_BEA = 0.0F;
    private static final double DEFAULT_SINGLE_SPEED = 1.2;
    private static final long LOCATION_UPDATE_INTERVAL_MS = 200L;

    private static final int HANDLER_MSG_ID = 0;
    private static final String SERVICE_GO_HANDLER_NAME = "ServiceGoLocation";

    private static volatile boolean sServiceRunning = false;

    private final MockSessionStateMachine mStateMachine = new MockSessionStateMachine(
            DEFAULT_LNG, DEFAULT_LAT, DEFAULT_ALT, DEFAULT_SINGLE_SPEED);
    private volatile MockSessionSnapshot mLatestSnapshot = mStateMachine.getSnapshot();
    private volatile long mLatestEpoch = mLatestSnapshot.getSessionEpoch();
    private double mDefaultSingleSpeed = DEFAULT_SINGLE_SPEED;
    private volatile double mJoystickSpeed = 0.0;
    private volatile double mJoystickDirLng = 0.0;
    private volatile double mJoystickDirLat = 0.0;
    private volatile float mJoystickBearing = 0f;

    private HandlerThread mLocHandlerThread;
    private Handler mLocHandler;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean isStop = false;
    private final ProviderHealth mProviderHealth = new ProviderHealth();
    private MockLocationGateway mGateway;
    private SimulationSessionController mSessionController;
    private final SnapshotRevisionGuard mDispatchRevisionGuard = new SnapshotRevisionGuard();
    private long mLastTickElapsedMs = 0L;

    private final CopyOnWriteArraySet<SessionStateListener> mSessionListeners = new CopyOnWriteArraySet<>();

    private static final int SERVICE_GO_NOTE_ID = 1;
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW = "ShowJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE = "HideJoyStick";
    private static final String SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE = "ToggleRoutePause";
    private static final String SERVICE_GO_NOTE_CHANNEL_ID = "SERVICE_GO_NOTE";
    private static final String SERVICE_GO_NOTE_CHANNEL_NAME = "SERVICE_GO_NOTE";
    private NoteActionReceiver mActReceiver;
    private NotificationManager mNotificationManager;

    private JoyStick mJoyStick;
    private final OverlayController mOverlayController = new OverlayController();

    private final ServiceGoBinder mBinder = new ServiceGoBinder();

    public interface SessionStateListener {
        void onSessionStateChanged(@NonNull MockSessionSnapshot snapshot);
    }

    public static boolean isServiceRunning() {
        return sServiceRunning;
    }

    public ProviderHealth getProviderHealth() {
        return mProviderHealth;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (!BaiduSdkInitializer.ensureInitialized(getApplicationContext())) {
            XLog.w("ServiceGo: 未同意隐私协议，拒绝启动模拟服务");
            stopSelf();
            return;
        }
        sServiceRunning = true;
        isStop = false;

        mGateway = new MockLocationGateway(this);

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
        if (!BaiduSdkInitializer.ensureInitialized(getApplicationContext())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (isStop) {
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

        // D4 决策：进程被系统回收后不自动恢复模拟，避免用户不知情时后台继续修改位置
        return START_NOT_STICKY;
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
            mOverlayController.destroy();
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
        if (mLocHandler == null || isStop) {
            XLog.w("ServiceGo: 命令被拒绝(handler=" + (mLocHandler != null) + ", isStop=" + isStop + ")");
            return;
        }
        if (mSessionController != null) {
            mSessionController.submit(() -> {
                task.run();
                return null;
            }, (snapshot, error) -> {
                if (error != null) {
                    XLog.e("ServiceGo: 命令执行异常", error);
                }
            });
        } else {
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

        ProviderHealth.Status health = mProviderHealth.getStatus();
        if (health == ProviderHealth.Status.DEGRADED) {
            contentText = contentText + " · " + getString(R.string.note_provider_degraded);
        } else if (health == ProviderHealth.Status.FAILED) {
            contentText = contentText + " · " + getString(R.string.note_provider_failed);
        }
        builder.setContentText(contentText);
        return builder.build();
    }

    private void refreshNotification(MockSessionSnapshot snapshot) {
        // D5：运行中悬浮窗权限被撤销时安全清理 View，核心模拟继续在后台运行
        mOverlayController.syncPermission(this);
        if (mOverlayController.get() == null) {
            mJoyStick = null;
        }
        if (mNotificationManager != null && !isStop) {
            mNotificationManager.notify(SERVICE_GO_NOTE_ID, buildNotification(snapshot));
        }
    }

    private void initJoyStick() {
        // D5：悬浮窗是可选增强，无权限时核心模拟照常在后台运行
        mJoyStick = mOverlayController.ensureCreated(this, new JoyStick.JoyStickClickListener() {
            @Override
            public void onMoveInfo(double speed, double dirLng, double dirLat, double angle) {
                // 摇杆只更新运动向量，位置推进统一在 200ms tick 中完成
                if (isStop) {
                    return;
                }
                mJoystickSpeed = speed;
                mJoystickDirLng = dirLng;
                mJoystickDirLat = dirLat;
                mJoystickBearing = (float) angle;
            }

            @Override
            public void onPositionInfo(double lng, double lat, double alt) {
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
        if (mJoyStick == null) {
            XLog.w("ServiceGo: 无悬浮窗权限，跳过摇杆悬浮窗");
            return;
        }
        mOverlayController.show();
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
                } else if (snapshot.getMode() == MockMode.SINGLE_POINT) {
                    double[] delta = JoystickMotion.computeDelta(
                            mJoystickSpeed, mJoystickDirLng, mJoystickDirLat, deltaMs);
                    if (delta[0] != 0.0 || delta[1] != 0.0) {
                        mDefaultSingleSpeed = Math.max(0.0, mJoystickSpeed);
                        snapshot = mStateMachine.applyJoystickDelta(
                                mJoystickSpeed, delta[0], delta[1], mJoystickBearing);
                        publishSnapshot(snapshot, false, false, false, false);
                    }
                }

                if (snapshot.isActive()) {
                    setLocationNetwork(snapshot);
                    setLocationGPS(snapshot);
                    if (mProviderHealth.getStatus() != mLatestSnapshot.getProviderHealthStatus()) {
                        publishSnapshot(snapshot, false, false, false, true);
                    }
                }

                if (!isStop) {
                    sendEmptyMessageDelayed(HANDLER_MSG_ID, LOCATION_UPDATE_INTERVAL_MS);
                }
            }
        };

        mSessionController = new SimulationSessionController(mStateMachine, task -> {
            Handler handler = mLocHandler;
            if (handler != null) {
                handler.post(task);
            }
        });
        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void publishSnapshot(
            @NonNull MockSessionSnapshot snapshot,
            boolean exitRoute,
            boolean routeStarted,
            boolean syncSpeed,
            boolean shouldRefreshNotification
    ) {
        final MockSessionSnapshot published = snapshot.withProviderHealth(mProviderHealth.getStatus());
        mLatestSnapshot = published;
        final long capturedEpoch = published.getSessionEpoch();
        mLatestEpoch = capturedEpoch;

        mMainHandler.post(() -> dispatchSnapshotOnMainThread(
                published, capturedEpoch, exitRoute, routeStarted, syncSpeed, shouldRefreshNotification));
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
        if (!mDispatchRevisionGuard.shouldAccept(
                snapshot.getSessionEpoch(), snapshot.getRevision(), snapshot.getProviderHealthStatus())) {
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
                mOverlayController.destroy();
            mJoyStick = null;
            }
            removeTestProviderNetwork();
            removeTestProviderGPS();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        });
    }

    private void saveLastRouteSpeed(double speedMps) {
        double clamped = RouteEngine.normalizeSpeedMps(speedMps);
        PreferenceManager.getDefaultSharedPreferences(this)
                .edit()
                .putFloat(RouteActivity.PREF_ROUTE_LAST_SPEED, (float) clamped)
                .apply();
    }

    private void removeTestProviderGPS() {
        if (mGateway != null) {
            mGateway.removeProvider(LocationInjector.PROVIDER_GPS);
        }
        mProviderHealth.recordGps(false);
    }

    private void addTestProviderGPS() {
        boolean ok = mProviderHealth.register(mGateway, LocationInjector.PROVIDER_GPS);
        if (!ok) {
            XLog.e("SERVICEGO: ERROR - addTestProviderGPS");
        }
    }

    private void setLocationGPS(@NonNull MockSessionSnapshot snapshot) {
        boolean ok = mProviderHealth.inject(
                mGateway,
                LocationInjector.PROVIDER_GPS,
                snapshot.getWgsLng(),
                snapshot.getWgsLat(),
                snapshot.getAlt(),
                snapshot.getBearing(),
                snapshot.getSpeedMps());
        if (!ok) {
            XLog.e("SERVICEGO: ERROR - setLocationGPS");
        }
    }

    private void removeTestProviderNetwork() {
        if (mGateway != null) {
            mGateway.removeProvider(LocationInjector.PROVIDER_NETWORK);
        }
        mProviderHealth.recordNetwork(false);
    }

    private void addTestProviderNetwork() {
        boolean ok = mProviderHealth.register(mGateway, LocationInjector.PROVIDER_NETWORK);
        if (!ok) {
            XLog.e("SERVICEGO: ERROR - addTestProviderNetwork");
        }
    }

    private void setLocationNetwork(@NonNull MockSessionSnapshot snapshot) {
        boolean ok = mProviderHealth.inject(
                mGateway,
                LocationInjector.PROVIDER_NETWORK,
                snapshot.getWgsLng(),
                snapshot.getWgsLat(),
                snapshot.getAlt(),
                snapshot.getBearing(),
                snapshot.getSpeedMps());
        if (!ok) {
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
                    postToLocHandler(() -> mMainHandler.post(() -> {
                        if (!isStop && mJoyStick != null) {
                            mJoyStick.show();
                        }
                    }));
                } else if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE)) {
                    postToLocHandler(() -> mMainHandler.post(() -> {
                        if (!isStop && mJoyStick != null) {
                            mJoyStick.hide();
                        }
                    }));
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
            if (mSessionController != null && mLocHandler != null) {
                mSessionController.submit(() -> {
                    stopAllInternal();
                    return null;
                }, null);
            } else if (mLocHandler != null) {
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
