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
import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteSnapshot;
import com.yingsuo.utils.CompatUtils;

import java.util.List;
import java.util.Locale;

public class ServiceGo extends Service {
    // 定位相关变量
    public static final double DEFAULT_LAT = 36.667662;
    public static final double DEFAULT_LNG = 117.027707;
    public static final double DEFAULT_ALT = 55.0D;
    public static final float DEFAULT_BEA = 0.0F;
    private static final long LOCATION_UPDATE_INTERVAL_MS = 200L;

    private volatile double mCurLat = DEFAULT_LAT;
    private volatile double mCurLng = DEFAULT_LNG;
    private volatile double mCurAlt = DEFAULT_ALT;
    private volatile float mCurBea = DEFAULT_BEA;
    private volatile double mSpeed = 1.2;        /* 默认的速度，单位 m/s */
    private static final int HANDLER_MSG_ID = 0;
    private static final String SERVICE_GO_HANDLER_NAME = "ServiceGoLocation";
    private LocationManager mLocManager;
    private HandlerThread mLocHandlerThread;
    private Handler mLocHandler;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean isStop = false;
    private long mLastTickElapsedMs = 0L;

    // 轨迹模式引擎与状态
    private final RouteEngine mRouteEngine = new RouteEngine();
    private volatile boolean isRouteMode = false;
    private volatile boolean mRouteFinishNotified = false;
    private RouteStateListener mRouteStateListener;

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

    public interface RouteStateListener {
        void onRouteStateChanged(RouteSnapshot snapshot);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return mBinder;
    }

    @Override
    public void onCreate() {
        super.onCreate();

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
        if (intent != null && intent.hasExtra(MainActivity.LNG_MSG_ID)) {
            if (isRouteMode) {
                stopRouteInternal();
            }
            mCurLng = intent.getDoubleExtra(MainActivity.LNG_MSG_ID, DEFAULT_LNG);
            mCurLat = intent.getDoubleExtra(MainActivity.LAT_MSG_ID, DEFAULT_LAT);
            mCurAlt = intent.getDoubleExtra(MainActivity.ALT_MSG_ID, DEFAULT_ALT);

            mJoyStick.setCurrentPosition(mCurLng, mCurLat, mCurAlt);
        }

        return super.onStartCommand(intent, flags, startId);
    }

    @Override
    public void onDestroy() {
        isStop = true;
        mRouteStateListener = null;
        mRouteEngine.stop();
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        mLocHandlerThread.quit();
        mMainHandler.removeCallbacksAndMessages(null);

        mJoyStick.destroy();

        removeTestProviderNetwork();
        removeTestProviderGPS();

        unregisterReceiver(mActReceiver);
        stopForeground(STOP_FOREGROUND_REMOVE);

        super.onDestroy();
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

        CompatUtils.startForegroundLocationCompat(this, SERVICE_GO_NOTE_ID, buildNotification(null));
    }

    private Notification buildNotification(RouteSnapshot routeSnapshot) {
        Intent clickIntent = new Intent(this, isRouteMode ? RouteActivity.class : MainActivity.class);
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

        if (isRouteMode && routeSnapshot != null) {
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

    private void refreshNotification(RouteSnapshot snapshot) {
        if (mNotificationManager != null && !isStop) {
            mNotificationManager.notify(SERVICE_GO_NOTE_ID, buildNotification(snapshot));
        }
    }

    private void initJoyStick() {
        mJoyStick = new JoyStick(this);
        mJoyStick.setListener(new JoyStick.JoyStickClickListener() {
            @Override
            public void onMoveInfo(double speed, double disLng, double disLat, double angle) {
                if (isRouteMode) {
                    return;
                }
                mSpeed = speed;
                // 根据当前的经纬度和距离，计算下一个经纬度
                // Latitude: 1 deg = 110.574 km // 纬度的每度的距离大约为 110.574km
                // Longitude: 1 deg = 111.320*cos(latitude) km  // 经度的每度的距离从0km到111km不等
                // 具体见：http://wp.mlab.tw/?p=2200
                mCurLng += disLng / (111.320 * Math.cos(Math.abs(mCurLat) * Math.PI / 180));
                mCurLat += disLat / 110.574;
                mCurBea = (float) angle;
            }

            @Override
            public void onPositionInfo(double lng, double lat, double alt) {
                if (isRouteMode) {
                    return;
                }
                mCurLng = lng;
                mCurLat = lat;
                mCurAlt = alt;
            }

            @Override
            public void onSpeedChanged(double speed) {
                mSpeed = speed;
                if (isRouteMode) {
                    saveLastRouteSpeed(speed);
                    mRouteEngine.setSpeed(speed);
                    RouteSnapshot snapshot = mRouteEngine.getSnapshot();
                    refreshNotification(snapshot);
                    notifyRouteSnapshot(snapshot);
                }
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

                if (isRouteMode && mRouteEngine.isActive()) {
                    RouteSnapshot snapshot = mRouteEngine.step(deltaMs);
                    mCurLat = snapshot.getWgsLat();
                    mCurLng = snapshot.getWgsLng();
                    mCurBea = snapshot.getBearing();
                    mSpeed = snapshot.getSpeedMps();

                    boolean shouldNotifyFinish = snapshot.isFinished() && !mRouteFinishNotified;
                    if (shouldNotifyFinish) {
                        mRouteFinishNotified = true;
                    }
                    mMainHandler.post(() -> {
                        if (!isStop && isRouteMode) {
                            mJoyStick.updateRouteState(
                                    snapshot.getWgsLng(),
                                    snapshot.getWgsLat(),
                                    mCurAlt,
                                    snapshot.getBearing(),
                                    snapshot.isRunning()
                            );
                            if (shouldNotifyFinish) {
                                refreshNotification(snapshot);
                            }
                            if (mRouteStateListener != null) {
                                mRouteStateListener.onRouteStateChanged(snapshot);
                            }
                        }
                    });
                }

                setLocationNetwork();
                setLocationGPS();

                if (!isStop) {
                    sendEmptyMessageDelayed(HANDLER_MSG_ID, LOCATION_UPDATE_INTERVAL_MS);
                }
            }
        };

        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void notifyRouteSnapshot(RouteSnapshot snapshot) {
        mMainHandler.post(() -> {
            if (!isStop) {
                if (isRouteMode) {
                    mJoyStick.updateRouteState(
                            snapshot.getWgsLng(),
                            snapshot.getWgsLat(),
                            mCurAlt,
                            snapshot.getBearing(),
                            snapshot.isRunning()
                    );
                }
                if (mRouteStateListener != null) {
                    mRouteStateListener.onRouteStateChanged(snapshot);
                }
            }
        });
    }

    private void startRouteInternal(List<RoutePoint> points, double speedMps, RouteLoopMode loopMode, double alt) {
        mLocHandler.removeMessages(HANDLER_MSG_ID);
        mCurAlt = alt;
        mSpeed = speedMps;
        mRouteFinishNotified = false;
        isRouteMode = true;
        mRouteEngine.start(points, speedMps, loopMode);
        RouteSnapshot snapshot = mRouteEngine.getSnapshot();
        mCurLat = snapshot.getWgsLat();
        mCurLng = snapshot.getWgsLng();
        mCurBea = snapshot.getBearing();
        mLastTickElapsedMs = SystemClock.elapsedRealtime();

        mMainHandler.post(() -> {
            if (!isStop) {
                mJoyStick.setRouteMode(true, points);
                mJoyStick.syncSpeedSelection(speedMps);
                mJoyStick.updateRouteState(
                        snapshot.getWgsLng(),
                        snapshot.getWgsLat(),
                        mCurAlt,
                        snapshot.getBearing(),
                        snapshot.isRunning()
                );
                mJoyStick.show();
                refreshNotification(snapshot);
                if (mRouteStateListener != null) {
                    mRouteStateListener.onRouteStateChanged(snapshot);
                }
            }
        });

        mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
    }

    private void pauseRouteInternal() {
        if (!isRouteMode) {
            return;
        }
        mRouteEngine.pause();
        RouteSnapshot snapshot = mRouteEngine.getSnapshot();
        mSpeed = snapshot.getSpeedMps();
        mMainHandler.post(() -> refreshNotification(snapshot));
        notifyRouteSnapshot(snapshot);
    }

    private void resumeRouteInternal() {
        if (!isRouteMode) {
            return;
        }
        mRouteEngine.resume();
        mLastTickElapsedMs = SystemClock.elapsedRealtime();
        RouteSnapshot snapshot = mRouteEngine.getSnapshot();
        mSpeed = snapshot.getSpeedMps();
        mMainHandler.post(() -> refreshNotification(snapshot));
        notifyRouteSnapshot(snapshot);
    }

    private void stopRouteInternal() {
        if (!isRouteMode) {
            return;
        }
        isRouteMode = false;
        mRouteFinishNotified = false;
        mRouteEngine.stop();
        RouteSnapshot stoppedSnapshot = mRouteEngine.getSnapshot();
        mMainHandler.post(() -> {
            if (!isStop) {
                mJoyStick.setRouteMode(false, null);
                mJoyStick.setCurrentPosition(mCurLng, mCurLat, mCurAlt);
                refreshNotification(null);
                if (mRouteStateListener != null) {
                    mRouteStateListener.onRouteStateChanged(stoppedSnapshot);
                }
            }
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
            if (mLocManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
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

    private void setLocationGPS() {
        try {
            // 尽可能模拟真实的 GPS 数据
            Location loc = new Location(LocationManager.GPS_PROVIDER);
            loc.setAccuracy(Criteria.ACCURACY_FINE);    // 设定此位置的估计水平精度，以米为单位。
            loc.setAltitude(mCurAlt);                     // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(mCurBea);                       // 方向（度）
            loc.setLatitude(mCurLat);                   // 纬度（度）
            loc.setLongitude(mCurLng);                  // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed((float) mSpeed);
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
            if (mLocManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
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

    private void setLocationNetwork() {
        try {
            // 尽可能模拟真实的 NETWORK 数据
            Location loc = new Location(LocationManager.NETWORK_PROVIDER);
            loc.setAccuracy(Criteria.ACCURACY_COARSE);  // 设定此位置的估计水平精度，以米为单位。
            loc.setAltitude(mCurAlt);                     // 设置高度，在 WGS 84 参考坐标系中的米
            loc.setBearing(mCurBea);                       // 方向（度）
            loc.setLatitude(mCurLat);                   // 纬度（度）
            loc.setLongitude(mCurLng);                  // 经度（度）
            loc.setTime(System.currentTimeMillis());    // 本地时间
            loc.setSpeed((float) mSpeed);
            loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());

            mLocManager.setTestProviderLocation(LocationManager.NETWORK_PROVIDER, loc);
        } catch (Exception e) {
            XLog.e("SERVICEGO: ERROR - setLocationNetwork");
        }
    }

    public class NoteActionReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action != null) {
                if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_SHOW)) {
                    mJoyStick.show();
                } else if (action.equals(SERVICE_GO_NOTE_ACTION_JOYSTICK_HIDE)) {
                    mJoyStick.hide();
                } else if (action.equals(SERVICE_GO_NOTE_ACTION_ROUTE_TOGGLE_PAUSE)) {
                    if (isRouteMode) {
                        RouteSnapshot snapshot = mRouteEngine.getSnapshot();
                        if (snapshot.isPaused()) {
                            resumeRouteInternal();
                        } else if (snapshot.isRunning()) {
                            pauseRouteInternal();
                        }
                    }
                }
            }
        }
    }

    public class ServiceGoBinder extends Binder {
        public void setPosition(double lng, double lat, double alt) {
            if (isRouteMode) {
                stopRouteInternal();
            }
            mLocHandler.removeMessages(HANDLER_MSG_ID);
            mCurLng = lng;
            mCurLat = lat;
            mCurAlt = alt;
            mLastTickElapsedMs = SystemClock.elapsedRealtime();
            mLocHandler.sendEmptyMessage(HANDLER_MSG_ID);
            mJoyStick.setCurrentPosition(mCurLng, mCurLat, mCurAlt);
        }

        public void startRoute(List<RoutePoint> points, double speedMps, RouteLoopMode loopMode, double alt) {
            startRouteInternal(points, speedMps, loopMode, alt);
        }

        public void pauseRoute() {
            pauseRouteInternal();
        }

        public void resumeRoute() {
            resumeRouteInternal();
        }

        public void stopRoute() {
            stopRouteInternal();
        }

        public void setRouteSpeed(double speedMps) {
            if (!isRouteMode) {
                return;
            }
            mSpeed = speedMps;
            saveLastRouteSpeed(speedMps);
            mRouteEngine.setSpeed(speedMps);
            RouteSnapshot snapshot = mRouteEngine.getSnapshot();
            mMainHandler.post(() -> {
                if (!isStop) {
                    mJoyStick.syncSpeedSelection(speedMps);
                    refreshNotification(snapshot);
                    if (mRouteStateListener != null) {
                        mRouteStateListener.onRouteStateChanged(snapshot);
                    }
                }
            });
        }

        public void setRouteLoopMode(RouteLoopMode loopMode) {
            if (!isRouteMode) {
                return;
            }
            mRouteEngine.setLoopMode(loopMode);
            RouteSnapshot snapshot = mRouteEngine.getSnapshot();
            notifyRouteSnapshot(snapshot);
        }

        public boolean isRouteMode() {
            return isRouteMode;
        }

        public RouteSnapshot getRouteSnapshot() {
            return mRouteEngine.getSnapshot();
        }

        public List<RoutePoint> getRoutePoints() {
            return mRouteEngine.getPoints();
        }

        public void setRouteStateListener(RouteStateListener listener) {
            mRouteStateListener = listener;
        }
    }
}
