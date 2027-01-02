package com.yingsuo.gogogo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.preference.PreferenceManager;

import com.baidu.location.BDAbstractLocationListener;
import com.baidu.location.BDLocation;
import com.baidu.location.LocationClient;
import com.baidu.location.LocationClientOption;
import com.baidu.mapapi.map.BaiduMap;
import com.baidu.mapapi.map.BitmapDescriptor;
import com.baidu.mapapi.map.DotOptions;
import com.baidu.mapapi.map.MapPoi;
import com.baidu.mapapi.map.MapStatus;
import com.baidu.mapapi.map.MapStatusUpdateFactory;
import com.baidu.mapapi.map.MapView;
import com.baidu.mapapi.map.MarkerOptions;
import com.baidu.mapapi.map.MyLocationConfiguration;
import com.baidu.mapapi.map.MyLocationData;
import com.baidu.mapapi.map.Polyline;
import com.baidu.mapapi.map.PolylineOptions;
import com.baidu.mapapi.model.LatLng;
import com.elvishew.xlog.XLog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.yingsuo.database.RouteLibraryRepository;
import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteRecord;
import com.yingsuo.route.RouteSnapshot;
import com.yingsuo.service.MockSessionSnapshot;
import com.yingsuo.service.SimulationClientRepository;
import com.yingsuo.service.ProviderHealth;
import com.yingsuo.service.ServiceGo;
import com.yingsuo.utils.AppExecutors;
import com.yingsuo.utils.CompatUtils;
import com.yingsuo.utils.GoUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class RouteActivity extends BaseActivity {
    public static final String PREF_ROUTE_LAST_SPEED = "route_last_speed";
    private static final double MIN_SPEED_MPS = RouteEngine.MIN_SPEED_MPS;
    private static final double MAX_SPEED_MPS = RouteEngine.MAX_SPEED_MPS;
    private static final double SPEED_STEP_MPS = 0.1;
    private static final double MIN_CROSSHAIR_DRAG_METERS = 3.0;

    private SharedPreferences sharedPreferences;
    private RouteLibraryRepository mRouteRepository;

    private MapView mMapView;
    private BaiduMap mBaiduMap;
    private LocationClient mLocClient;
    private boolean isFirstLoc = true;
    private double mCurrentLat = ServiceGo.DEFAULT_LAT;
    private double mCurrentLon = ServiceGo.DEFAULT_LNG;

    private final List<RoutePoint> mRoutePoints = new ArrayList<>();
    private long mCurrentRouteId = -1;
    private String mCurrentRouteName = null;

    private boolean mCrosshairMode = false;
    private boolean mCrosshairStarted = false;
    private boolean mGestureTracking = false;
    private float mDragStartZoom = 0f;
    private float mDragStartRotate = 0f;
    private float mDragStartOverlook = 0f;
    private Polyline mPreviewPolyline;
    private Polyline mClosingPolyline;

    private double mSpeedMps = 1.2;
    private RouteLoopMode mLoopMode = RouteLoopMode.PING_PONG;
    private boolean mRouteRunning = false;
    private boolean mRoutePaused = false;
    private boolean mRouteFinished = false;
    private boolean mFinishToastShown = false;

    private TextView mSummaryText;
    private ProgressBar mProgressBar;
    private ImageView mCrosshairView;
    private TextView mPreviewDistanceText;

    private FloatingActionButton mBtnSelectMode;
    private FloatingActionButton mBtnLoopMode;
    private TextView mLoopModeText;

    private TextView mSpeedText;
    private SeekBar mSpeedSeekBar;
    private ImageView mWalkIcon;
    private TextView mWalkLabel;
    private ImageView mRunIcon;
    private TextView mRunLabel;
    private ImageView mBikeIcon;
    private TextView mBikeLabel;

    private Button mBtnPrimary;
    private Button mBtnStop;
    private ImageButton mBtnUndo;
    private ImageButton mBtnClear;

    private SimulationClientRepository mRepository;
    private boolean mServiceBound = false;
    private boolean mPendingStartRoute = false;
    private ProviderHealth.Status mLastNotifiedProviderHealth = ProviderHealth.Status.HEALTHY;

    private final SimulationClientRepository.Listener mRepositoryListener = new SimulationClientRepository.Listener() {
        @Override
        public void onConnectionStateChanged(@NonNull SimulationClientRepository.ConnectionState state) {
            boolean connected = state == SimulationClientRepository.ConnectionState.CONNECTED;
            boolean wasConnected = mServiceBound;
            mServiceBound = connected;
            if (connected) {
                if (mPendingStartRoute) {
                    mPendingStartRoute = false;
                    startRouteInService();
                } else {
                    applySessionSnapshot(mRepository.getLatestSnapshot());
                }
            } else if (wasConnected) {
                mPendingStartRoute = false;
                applySessionSnapshot(null);
            }
        }

        @Override
        public void onSessionStateChanged(@NonNull MockSessionSnapshot snapshot) {
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    applySessionSnapshot(snapshot);
                }
            });
        }
    };

    private boolean isServiceConnected() {
        return mServiceBound && mRepository != null
                && mRepository.getConnectionState() == SimulationClientRepository.ConnectionState.CONNECTED;
    }

    private boolean isServiceRouteMode() {
        MockSessionSnapshot snapshot = mRepository != null ? mRepository.getLatestSnapshot() : null;
        return snapshot != null && snapshot.isRouteMode();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!BaiduSdkInitializer.ensureInitialized(getApplicationContext())) {
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
            return;
        }
        getWindow().setStatusBarColor(getResources().getColor(R.color.colorPrimary, getTheme()));
        setContentView(R.layout.activity_route);

        mRepository = new SimulationClientRepository(getApplicationContext());
        mRepository.addListener(mRepositoryListener);
        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);
        mSpeedMps = loadLastRouteSpeed();
        mRouteRepository = new RouteLibraryRepository(this);

        initToolbar();
        initViews();
        initMap();
        initMapLocation();
        updateUiState();
    }

    private void initToolbar() {
        Toolbar toolbar = findViewById(R.id.route_toolbar);
        setSupportActionBar(toolbar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle(R.string.app_route);
        }
    }

    private void initViews() {
        mSummaryText = findViewById(R.id.route_summary_text);
        mProgressBar = findViewById(R.id.route_progress_bar);
        mCrosshairView = findViewById(R.id.route_crosshair_view);
        mPreviewDistanceText = findViewById(R.id.route_preview_distance);

        mBtnSelectMode = findViewById(R.id.route_btn_select_mode);
        mBtnLoopMode = findViewById(R.id.route_btn_loop_mode);
        mLoopModeText = findViewById(R.id.route_loop_mode_text);

        mSpeedText = findViewById(R.id.route_speed_text);
        mSpeedSeekBar = findViewById(R.id.route_speed_seekbar);
        mWalkIcon = findViewById(R.id.route_speed_walk_icon);
        mWalkLabel = findViewById(R.id.route_speed_walk_label);
        mRunIcon = findViewById(R.id.route_speed_run_icon);
        mRunLabel = findViewById(R.id.route_speed_run_label);
        mBikeIcon = findViewById(R.id.route_speed_bike_icon);
        mBikeLabel = findViewById(R.id.route_speed_bike_label);

        mBtnPrimary = findViewById(R.id.route_btn_primary);
        mBtnStop = findViewById(R.id.route_btn_stop);
        mBtnUndo = findViewById(R.id.route_btn_undo);
        mBtnClear = findViewById(R.id.route_btn_clear);

        findViewById(R.id.route_btn_my_loc).setOnClickListener(v -> resetToCurrentLocation());
        findViewById(R.id.route_btn_zoom_in).setOnClickListener(v -> {
            if (mBaiduMap != null) {
                mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomIn());
            }
        });
        findViewById(R.id.route_btn_zoom_out).setOnClickListener(v -> {
            if (mBaiduMap != null) {
                mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomOut());
            }
        });

        RadioGroup mapTypeGroup = findViewById(R.id.route_map_type_group);
        mapTypeGroup.setOnCheckedChangeListener((group, checkedId) -> {
            if (mBaiduMap == null) {
                return;
            }
            if (checkedId == R.id.route_map_normal) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
            } else if (checkedId == R.id.route_map_satellite) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_SATELLITE);
            }
        });

        mBtnSelectMode.setOnClickListener(v -> toggleSelectMode());
        mBtnLoopMode.setOnClickListener(v -> cycleLoopMode());

        mBtnUndo.setOnClickListener(v -> {
            if (isRouteSessionActive()) {
                GoUtils.DisplayToast(this, getString(R.string.route_editing_locked));
                return;
            }
            if (!mRoutePoints.isEmpty()) {
                mRoutePoints.remove(mRoutePoints.size() - 1);
                if (mRoutePoints.isEmpty()) {
                    mCrosshairStarted = false;
                }
                clearPreviewOverlay();
                renderRouteOnMap();
                updateUiState();
            }
        });

        mBtnClear.setOnClickListener(v -> {
            if (isRouteSessionActive()) {
                GoUtils.DisplayToast(this, getString(R.string.route_editing_locked));
                return;
            }
            mRoutePoints.clear();
            mCurrentRouteId = -1;
            mCurrentRouteName = null;
            mCrosshairStarted = false;
            clearPreviewOverlay();
            renderRouteOnMap();
            updateUiState();
        });

        findViewById(R.id.route_speed_walk_item).setOnClickListener(v -> applyUserSpeed(
                getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2)));
        findViewById(R.id.route_speed_run_item).setOnClickListener(v -> applyUserSpeed(
                getConfiguredSpeed("setting_run", R.string.setting_run_default, 3.6)));
        findViewById(R.id.route_speed_bike_item).setOnClickListener(v -> applyUserSpeed(
                getConfiguredSpeed("setting_bike", R.string.setting_bike_default, 10.0)));

        mSpeedSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    double speed = MIN_SPEED_MPS + progress * SPEED_STEP_MPS;
                    applyUserSpeed(speed);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        mBtnPrimary.setOnClickListener(v -> onPrimaryActionClick());
        mBtnStop.setOnClickListener(v -> stopRouteSimulation());
    }

    private void initMap() {
        mMapView = findViewById(R.id.route_map_view);
        mMapView.showZoomControls(false);
        mBaiduMap = mMapView.getMap();
        mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
        mBaiduMap.setMyLocationEnabled(true);

        mBaiduMap.setOnMapClickListener(new BaiduMap.OnMapClickListener() {
            @Override
            public void onMapClick(LatLng point) {
                handleMapTap(point);
            }

            @Override
            public void onMapPoiClick(MapPoi poi) {
                if (poi != null) {
                    handleMapTap(poi.getPosition());
                }
            }
        });

        mBaiduMap.setOnMapStatusChangeListener(new BaiduMap.OnMapStatusChangeListener() {
            @Override
            public void onMapStatusChangeStart(MapStatus status) {
            }

            @Override
            public void onMapStatusChangeStart(MapStatus status, int reason) {
                if (!mCrosshairMode || !mCrosshairStarted || isRouteSessionActive()
                        || mRoutePoints.isEmpty() || status == null) {
                    mGestureTracking = false;
                    return;
                }
                if (reason == BaiduMap.OnMapStatusChangeListener.REASON_GESTURE) {
                    mGestureTracking = true;
                    mDragStartZoom = status.zoom;
                    mDragStartRotate = status.rotate;
                    mDragStartOverlook = status.overlook;
                } else {
                    mGestureTracking = false;
                }
            }

            @Override
            public void onMapStatusChange(MapStatus status) {
                if (!mGestureTracking || status == null || status.target == null || mRoutePoints.isEmpty()) {
                    return;
                }
                if (hasPinchOrRotateChanged(status)) {
                    mGestureTracking = false;
                    clearPreviewOverlay();
                    return;
                }
                updatePreviewOverlay(status.target);
            }

            @Override
            public void onMapStatusChangeFinish(MapStatus status) {
                if (!mGestureTracking || status == null || status.target == null || mRoutePoints.isEmpty()) {
                    mGestureTracking = false;
                    clearPreviewOverlay();
                    return;
                }
                boolean validDrag = !hasPinchOrRotateChanged(status);
                mGestureTracking = false;
                clearPreviewOverlay();

                if (!validDrag || isRouteSessionActive() || !mCrosshairMode || !mCrosshairStarted) {
                    return;
                }
                RoutePoint candidate = RoutePoint.fromBd09(status.target.longitude, status.target.latitude);
                RoutePoint last = mRoutePoints.get(mRoutePoints.size() - 1);
                double segMeters = RouteEngine.distanceMeters(
                        last.getWgsLat(), last.getWgsLng(),
                        candidate.getWgsLat(), candidate.getWgsLng()
                );
                if (segMeters >= MIN_CROSSHAIR_DRAG_METERS) {
                    mRoutePoints.add(candidate);
                    renderRouteOnMap();
                    updateUiState();
                }
            }
        });
    }

    private void initMapLocation() {
        try {
            mLocClient = new LocationClient(this);
            mLocClient.registerLocationListener(new BDAbstractLocationListener() {
                @Override
                public void onReceiveLocation(BDLocation bdLocation) {
                    if (bdLocation == null || mMapView == null) {
                        return;
                    }
                    mCurrentLat = bdLocation.getLatitude();
                    mCurrentLon = bdLocation.getLongitude();

                    if (!isRouteSessionActive()) {
                        MyLocationData locData = new MyLocationData.Builder()
                                .accuracy(bdLocation.getRadius())
                                .latitude(mCurrentLat)
                                .longitude(mCurrentLon)
                                .build();
                        mBaiduMap.setMyLocationData(locData);
                        mBaiduMap.setMyLocationConfiguration(
                                new MyLocationConfiguration(MyLocationConfiguration.LocationMode.NORMAL, true, null));
                    }

                    if (isFirstLoc) {
                        isFirstLoc = false;
                        MapStatus.Builder builder = new MapStatus.Builder();
                        builder.target(new LatLng(mCurrentLat, mCurrentLon)).zoom(17.0f);
                        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
                    }
                }
            });
            LocationClientOption option = new LocationClientOption();
            option.setLocationMode(LocationClientOption.LocationMode.Hight_Accuracy);
            option.setCoorType("bd09ll");
            option.setScanSpan(3000);
            option.setOpenGps(true);
            mLocClient.setLocOption(option);
            mLocClient.start();
        } catch (Exception e) {
            XLog.e("RouteActivity: initMapLocation error", e);
        }
    }

    private void toggleSelectMode() {
        if (isRouteSessionActive()) {
            GoUtils.DisplayToast(this, getString(R.string.route_editing_locked));
            return;
        }
        mCrosshairMode = !mCrosshairMode;
        mGestureTracking = false;
        clearPreviewOverlay();

        if (mCrosshairMode) {
            if (mRoutePoints.isEmpty()) {
                mCrosshairStarted = false;
                GoUtils.DisplayToast(this, getString(R.string.route_crosshair_tap_to_start));
            } else {
                mCrosshairStarted = true;
                GoUtils.DisplayToast(this, getString(R.string.route_crosshair_drag_to_add));
            }
        }
        updateSelectModeWidgets();
    }

    private void cycleLoopMode() {
        if (mLoopMode == RouteLoopMode.ONCE) {
            mLoopMode = RouteLoopMode.PING_PONG;
        } else if (mLoopMode == RouteLoopMode.PING_PONG) {
            mLoopMode = RouteLoopMode.LOOP;
        } else {
            mLoopMode = RouteLoopMode.ONCE;
        }
        updateLoopModeWidgets();
        updateClosingPolyline();
        if (isServiceConnected() && isServiceRouteMode()) {
            mRepository.setRouteLoopMode(mLoopMode);
        }
    }

    private void handleMapTap(LatLng point) {
        if (point == null) {
            return;
        }
        if (isRouteSessionActive()) {
            GoUtils.DisplayToast(this, getString(R.string.route_editing_locked));
            return;
        }
        if (mCrosshairMode) {
            if (mRoutePoints.isEmpty()) {
                LatLng center = (mBaiduMap != null && mBaiduMap.getMapStatus() != null
                        && mBaiduMap.getMapStatus().target != null)
                        ? mBaiduMap.getMapStatus().target
                        : point;
                mRoutePoints.add(RoutePoint.fromBd09(center.longitude, center.latitude));
                mCrosshairStarted = true;
                renderRouteOnMap();
                updateUiState();
                GoUtils.DisplayToast(this, getString(R.string.route_crosshair_start_added));
            }
            return;
        }

        mRoutePoints.add(RoutePoint.fromBd09(point.longitude, point.latitude));
        renderRouteOnMap();
        updateUiState();
    }

    private boolean hasPinchOrRotateChanged(MapStatus status) {
        if (Math.abs(status.zoom - mDragStartZoom) > 0.05f) {
            return true;
        }
        float rotateDelta = Math.abs(status.rotate - mDragStartRotate) % 360f;
        if (rotateDelta > 180f) {
            rotateDelta = 360f - rotateDelta;
        }
        if (rotateDelta > 1.5f) {
            return true;
        }
        return Math.abs(status.overlook - mDragStartOverlook) > 1.5f;
    }

    private void updatePreviewOverlay(LatLng centerTarget) {
        if (mBaiduMap == null || mRoutePoints.isEmpty() || centerTarget == null) {
            return;
        }
        RoutePoint last = mRoutePoints.get(mRoutePoints.size() - 1);
        List<LatLng> previewPoints = Arrays.asList(
                new LatLng(last.getBdLat(), last.getBdLng()),
                centerTarget
        );
        if (mPreviewPolyline == null) {
            mPreviewPolyline = (Polyline) mBaiduMap.addOverlay(new PolylineOptions()
                    .width(8)
                    .color(getResources().getColor(R.color.ui_map_route_preview_line, getTheme()))
                    .dottedLine(true)
                    .points(previewPoints));
        } else {
            mPreviewPolyline.setPoints(previewPoints);
        }

        RoutePoint candidate = RoutePoint.fromBd09(centerTarget.longitude, centerTarget.latitude);
        double segMeters = RouteEngine.distanceMeters(
                last.getWgsLat(), last.getWgsLng(),
                candidate.getWgsLat(), candidate.getWgsLng()
        );
        mPreviewDistanceText.setText(getString(R.string.route_preview_seg_distance, formatDistance(segMeters)));
        mPreviewDistanceText.setVisibility(View.VISIBLE);
    }

    private void clearPreviewOverlay() {
        if (mPreviewPolyline != null) {
            mPreviewPolyline.remove();
            mPreviewPolyline = null;
        }
        if (mPreviewDistanceText != null) {
            mPreviewDistanceText.setVisibility(View.GONE);
        }
    }

    private void renderRouteOnMap() {
        if (mBaiduMap == null) {
            return;
        }
        mBaiduMap.clear();
        mPreviewPolyline = null;
        mClosingPolyline = null;

        if (mRoutePoints.isEmpty()) {
            return;
        }

        BitmapDescriptor indicator = MainActivity.getMapIndicator(this);
        List<LatLng> bdLatLngs = new ArrayList<>(mRoutePoints.size());
        for (int i = 0; i < mRoutePoints.size(); i++) {
            RoutePoint p = mRoutePoints.get(i);
            LatLng latLng = new LatLng(p.getBdLat(), p.getBdLng());
            bdLatLngs.add(latLng);

            if ((i == 0 || i == mRoutePoints.size() - 1) && indicator != null) {
                mBaiduMap.addOverlay(new MarkerOptions().position(latLng).icon(indicator));
            } else {
                mBaiduMap.addOverlay(new DotOptions()
                        .center(latLng)
                        .radius(12)
                        .color(getResources().getColor(R.color.ui_map_route_marker, getTheme())));
            }
        }

        if (bdLatLngs.size() >= 2) {
            mBaiduMap.addOverlay(new PolylineOptions()
                    .width(10)
                    .color(getResources().getColor(R.color.ui_map_route_line, getTheme()))
                    .points(bdLatLngs));
        }

        updateClosingPolyline();
    }

    private void updateClosingPolyline() {
        if (mClosingPolyline != null) {
            mClosingPolyline.remove();
            mClosingPolyline = null;
        }
        if (mBaiduMap == null || mLoopMode != RouteLoopMode.LOOP || mRoutePoints.size() < 2) {
            return;
        }
        RoutePoint first = mRoutePoints.get(0);
        RoutePoint last = mRoutePoints.get(mRoutePoints.size() - 1);
        List<LatLng> closingPoints = Arrays.asList(
                new LatLng(last.getBdLat(), last.getBdLng()),
                new LatLng(first.getBdLat(), first.getBdLng())
        );
        mClosingPolyline = (Polyline) mBaiduMap.addOverlay(new PolylineOptions()
                .width(7)
                .color(getResources().getColor(R.color.ui_map_route_closing_line, getTheme()))
                .dottedLine(true)
                .points(closingPoints));
    }

    private double loadLastRouteSpeed() {
        float saved = sharedPreferences.getFloat(PREF_ROUTE_LAST_SPEED, -1f);
        if (saved >= MIN_SPEED_MPS && saved <= MAX_SPEED_MPS) {
            return saved;
        }
        return getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2);
    }

    private void saveLastRouteSpeed(double speedMps) {
        double clamped = Math.max(MIN_SPEED_MPS, Math.min(MAX_SPEED_MPS, speedMps));
        sharedPreferences.edit().putFloat(PREF_ROUTE_LAST_SPEED, (float) clamped).apply();
    }

    private void applyUserSpeed(double speedMps) {
        mSpeedMps = Math.max(MIN_SPEED_MPS, Math.min(MAX_SPEED_MPS, speedMps));
        saveLastRouteSpeed(mSpeedMps);
        updateSpeedWidgets();
        if (isServiceConnected() && isServiceRouteMode()) {
            mRepository.setRouteSpeed(mSpeedMps);
        } else {
            updateUiState();
        }
    }

    private void onPrimaryActionClick() {
        if (!isRouteSessionActive()) {
            startRouteSimulation();
        } else if (mRouteFinished) {
            startRouteSimulation();
        } else if (mRoutePaused) {
            if (isServiceConnected()) {
                mRepository.resumeRoute();
            }
        } else {
            if (isServiceConnected()) {
                mRepository.pauseRoute();
            }
        }
    }

    private void startRouteSimulation() {
        if (mRoutePoints.size() < 2) {
            GoUtils.DisplayToast(this, getString(R.string.route_need_two_points));
            return;
        }
        if (!CompatUtils.hasLocationPermission(this)) {
            GoUtils.DisplayToast(this, getString(R.string.app_error_permission));
            return;
        }
        if (!GoUtils.isGpsOpened(this)) {
            GoUtils.showEnableGpsDialog(this);
            return;
        }
        // D5：悬浮窗仅用于增强操作，无权限不再阻断后台模拟
        if (!CompatUtils.isMockLocationAllowed(this)) {
            GoUtils.showEnableMockLocationDialog(this);
            return;
        }

        mFinishToastShown = false;
        mGestureTracking = false;
        clearPreviewOverlay();
        Intent serviceIntent = new Intent(this, ServiceGo.class);
        startForegroundService(serviceIntent);
        if (isServiceConnected()) {
            startRouteInService();
        } else {
            mPendingStartRoute = true;
            if (mRepository != null) {
                mRepository.connect();
            }
        }
    }

    private void startRouteInService() {
        if (!isServiceConnected() || mRoutePoints.size() < 2) {
            return;
        }
        double alt;
        try {
            alt = Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
        } catch (NumberFormatException e) {
            alt = ServiceGo.DEFAULT_ALT;
        }
        mRepository.startRoute(new ArrayList<>(mRoutePoints), mSpeedMps, mLoopMode, alt);
        // 运行状态以服务端权威快照为准，避免命令被拒绝时 UI 仍显示运行
    }

    private void stopRouteSimulation() {
        mPendingStartRoute = false;
        boolean wasConnected = isServiceConnected();
        if (wasConnected) {
            mRepository.stopSimulation();
        }
        if (mRepository != null) {
            mRepository.disconnect();
        }
        mServiceBound = false;
        if (!wasConnected) {
            stopService(new Intent(this, ServiceGo.class));
        }
        resetRouteUiToIdle();
    }

    private void resetRouteUiToIdle() {
        mRouteRunning = false;
        mRoutePaused = false;
        mRouteFinished = false;
        mFinishToastShown = false;
        updateUiState();
    }

    private void applySessionSnapshot(MockSessionSnapshot snapshot) {
        ProviderHealth.Status health = snapshot != null
                ? snapshot.getProviderHealthStatus() : ProviderHealth.Status.HEALTHY;
        if (health != mLastNotifiedProviderHealth) {
            mLastNotifiedProviderHealth = health;
            if (health == ProviderHealth.Status.DEGRADED) {
                GoUtils.DisplayToast(this, getString(R.string.note_provider_degraded));
            } else if (health == ProviderHealth.Status.FAILED) {
                GoUtils.DisplayToast(this, getString(R.string.note_provider_failed));
            }
        }
        if (snapshot == null || !snapshot.isRouteMode()) {
            resetRouteUiToIdle();
            return;
        }
        List<RoutePoint> activePoints = snapshot.getRoutePoints();
        if (activePoints != null && activePoints.size() >= 2 && !isSameRoutePoints(mRoutePoints, activePoints)) {
            mRoutePoints.clear();
            mRoutePoints.addAll(activePoints);
            mCrosshairStarted = true;
            renderRouteOnMap();
            RoutePoint first = mRoutePoints.get(0);
            mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newLatLngZoom(
                    new LatLng(first.getBdLat(), first.getBdLng()), 17.0f));
        }
        applySnapshot(snapshot.getRouteSnapshot());
    }

    private boolean isSameRoutePoints(List<RoutePoint> local, List<RoutePoint> remote) {
        if (local.size() != remote.size()) {
            return false;
        }
        for (int i = 0; i < local.size(); i++) {
            RoutePoint a = local.get(i);
            RoutePoint b = remote.get(i);
            if (Double.compare(a.getWgsLat(), b.getWgsLat()) != 0
                    || Double.compare(a.getWgsLng(), b.getWgsLng()) != 0) {
                return false;
            }
        }
        return true;
    }

    private void applySnapshot(RouteSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        boolean wasActive = isRouteSessionActive();
        mRouteRunning = snapshot.isRunning();
        mRoutePaused = snapshot.isPaused();
        mRouteFinished = snapshot.isFinished();

        if (!wasActive && !snapshot.isRunning() && !snapshot.isPaused() && !snapshot.isFinished()) {
            updateUiState();
            return;
        }

        if (snapshot.getSpeedMps() > 0.05) {
            mSpeedMps = snapshot.getSpeedMps();
        }
        if (mLoopMode != snapshot.getLoopMode()) {
            mLoopMode = snapshot.getLoopMode();
            updateClosingPolyline();
        }
        updateLoopModeWidgets();
        updateSpeedWidgets();

        if (snapshot.getTotalMeters() > 0 && (snapshot.isRunning() || snapshot.isPaused() || snapshot.isFinished())) {
            mProgressBar.setVisibility(View.VISIBLE);
            mProgressBar.setProgress(Math.round(snapshot.getProgress() * 1000f));
            mSummaryText.setText(String.format(
                    Locale.getDefault(),
                    getString(R.string.route_progress_format),
                    formatDistance(snapshot.getTraveledMeters()),
                    formatDistance(snapshot.getTotalMeters()),
                    snapshot.getLapCount() + 1
            ));

            MyLocationData locData = new MyLocationData.Builder()
                    .latitude(snapshot.getBdLat())
                    .longitude(snapshot.getBdLng())
                    .direction(snapshot.getBearing())
                    .build();
            mBaiduMap.setMyLocationData(locData);
            mBaiduMap.setMyLocationConfiguration(
                    new MyLocationConfiguration(MyLocationConfiguration.LocationMode.NORMAL, true, null));

            if (snapshot.isFinished() && !mFinishToastShown) {
                mFinishToastShown = true;
                GoUtils.DisplayToast(this, getString(R.string.route_finished_toast));
            }
        }
        updateButtonsState();
    }

    private void updateUiState() {
        updateSpeedWidgets();
        updateLoopModeWidgets();

        if (!isRouteSessionActive()) {
            mProgressBar.setVisibility(View.GONE);
            mProgressBar.setProgress(0);
            if (mRoutePoints.size() < 2) {
                mSummaryText.setText(R.string.route_tips_tap_map);
            } else {
                double totalDist = RouteEngine.totalDistanceMeters(mRoutePoints);
                long estSec = Math.round(totalDist / Math.max(0.1, mSpeedMps));
                mSummaryText.setText(String.format(
                        Locale.getDefault(),
                        getString(R.string.route_summary_format),
                        formatDistance(totalDist),
                        mRoutePoints.size(),
                        formatDuration(estSec)
                ));
            }
        }
        updateButtonsState();
    }

    private void updateButtonsState() {
        boolean active = isRouteSessionActive();
        mBtnUndo.setEnabled(!active && !mRoutePoints.isEmpty());
        mBtnUndo.setAlpha(mBtnUndo.isEnabled() ? 1.0f : 0.4f);
        mBtnClear.setEnabled(!active && !mRoutePoints.isEmpty());
        mBtnClear.setAlpha(mBtnClear.isEnabled() ? 1.0f : 0.4f);

        mBtnStop.setEnabled(active);
        if (!active || mRouteFinished) {
            mBtnPrimary.setText(R.string.route_btn_start);
        } else if (mRoutePaused) {
            mBtnPrimary.setText(R.string.route_btn_resume);
        } else {
            mBtnPrimary.setText(R.string.route_btn_pause);
        }
        updateSelectModeWidgets();
    }

    private void updateSelectModeWidgets() {
        boolean active = isRouteSessionActive();
        mBtnSelectMode.setEnabled(!active);
        mBtnSelectMode.setAlpha(active ? 0.5f : 1.0f);

        if (mCrosshairMode) {
            mBtnSelectMode.setBackgroundTintList(ColorStateList.valueOf(
                    getResources().getColor(R.color.ui_accent_info, getTheme())));
            mBtnSelectMode.setImageResource(R.drawable.ic_crosshair);
            mBtnSelectMode.setImageTintList(
                    ColorStateList.valueOf(getResources().getColor(R.color.ui_on_brand, getTheme())));
            mBtnSelectMode.setContentDescription(getString(R.string.route_mode_crosshair));
            mCrosshairView.setVisibility(active ? View.GONE : View.VISIBLE);
            if (active) {
                clearPreviewOverlay();
            }
        } else {
            mBtnSelectMode.setBackgroundTintList(
                    ColorStateList.valueOf(getResources().getColor(R.color.ui_on_brand, getTheme())));
            mBtnSelectMode.setImageResource(R.drawable.ic_touch_select);
            mBtnSelectMode.setImageTintList(
                    ColorStateList.valueOf(getResources().getColor(R.color.ui_text_primary, getTheme())));
            mBtnSelectMode.setContentDescription(getString(R.string.route_mode_finger));
            mCrosshairView.setVisibility(View.GONE);
            clearPreviewOverlay();
        }
    }

    private void updateLoopModeWidgets() {
        mBtnLoopMode.setBackgroundTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.ui_on_brand, getTheme())));
        mBtnLoopMode.setImageTintList(
                ColorStateList.valueOf(getResources().getColor(R.color.ui_brand_accent, getTheme())));
        if (mLoopMode == RouteLoopMode.ONCE) {
            mBtnLoopMode.setImageResource(R.drawable.ic_loop_once);
            mLoopModeText.setText(R.string.route_loop_once);
            mBtnLoopMode.setContentDescription(getString(R.string.route_loop_once));
        } else if (mLoopMode == RouteLoopMode.LOOP) {
            mBtnLoopMode.setImageResource(R.drawable.ic_loop_circle);
            mLoopModeText.setText(R.string.route_loop_loop);
            mBtnLoopMode.setContentDescription(getString(R.string.route_loop_loop));
        } else {
            mBtnLoopMode.setImageResource(R.drawable.ic_loop_ping_pong);
            mLoopModeText.setText(R.string.route_loop_ping_pong);
            mBtnLoopMode.setContentDescription(getString(R.string.route_loop_ping_pong));
        }
    }

    private void updateSpeedWidgets() {
        mSpeedText.setText(String.format(
                Locale.getDefault(),
                getString(R.string.route_speed_compact),
                mSpeedMps
        ));
        int progress = (int) Math.round((mSpeedMps - MIN_SPEED_MPS) / SPEED_STEP_MPS);
        progress = Math.max(0, Math.min(mSpeedSeekBar.getMax(), progress));
        if (mSpeedSeekBar.getProgress() != progress) {
            mSpeedSeekBar.setProgress(progress);
        }

        double walk = getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2);
        double run = getConfiguredSpeed("setting_run", R.string.setting_run_default, 3.6);
        double bike = getConfiguredSpeed("setting_bike", R.string.setting_bike_default, 10.0);
        int accent = getResources().getColor(R.color.ui_brand_accent, getTheme());
        int normal = getResources().getColor(R.color.ui_text_primary, getTheme());

        boolean isWalk = Math.abs(mSpeedMps - walk) < 0.05;
        boolean isRun = Math.abs(mSpeedMps - run) < 0.05;
        boolean isBike = Math.abs(mSpeedMps - bike) < 0.05;

        mWalkIcon.setColorFilter(isWalk ? accent : normal);
        mWalkLabel.setTextColor(isWalk ? accent : normal);
        mRunIcon.setColorFilter(isRun ? accent : normal);
        mRunLabel.setTextColor(isRun ? accent : normal);
        mBikeIcon.setColorFilter(isBike ? accent : normal);
        mBikeLabel.setTextColor(isBike ? accent : normal);
    }

    private boolean isRouteSessionActive() {
        return mRouteRunning || mRoutePaused || mRouteFinished;
    }

    private void resetToCurrentLocation() {
        if (mBaiduMap == null) {
            return;
        }
        MapStatus.Builder builder = new MapStatus.Builder();
        builder.target(new LatLng(mCurrentLat, mCurrentLon)).zoom(17.0f);
        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
    }

    private double getConfiguredSpeed(String key, int defaultResId, double fallback) {
        try {
            return Double.parseDouble(sharedPreferences.getString(key, getString(defaultResId)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String formatDistance(double meters) {
        if (meters >= 1000.0) {
            return String.format(Locale.getDefault(), "%.2f km", meters / 1000.0);
        }
        return String.format(Locale.getDefault(), "%.0f m", meters);
    }

    private String formatDuration(long seconds) {
        long min = seconds / 60;
        long sec = seconds % 60;
        if (min >= 60) {
            long hr = min / 60;
            min = min % 60;
            return String.format(Locale.getDefault(), "%d小时%d分", hr, min);
        }
        if (min > 0) {
            return String.format(Locale.getDefault(), "%d分%d秒", min, sec);
        }
        return String.format(Locale.getDefault(), "%d秒", sec);
    }

    private String formatLoopModeLabel(RouteLoopMode mode) {
        if (mode == RouteLoopMode.ONCE) {
            return getString(R.string.route_loop_once);
        }
        if (mode == RouteLoopMode.LOOP) {
            return getString(R.string.route_loop_loop);
        }
        return getString(R.string.route_loop_ping_pong);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_route, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            finish();
            return true;
        } else if (id == R.id.action_route_save) {
            showSaveRouteDialog();
            return true;
        } else if (id == R.id.action_route_library) {
            showRouteLibraryDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showSaveRouteDialog() {
        if (mRoutePoints.size() < 2) {
            GoUtils.DisplayToast(this, getString(R.string.route_need_two_points));
            return;
        }
        final EditText input = new EditText(this);
        String defaultName = !TextUtils.isEmpty(mCurrentRouteName)
                ? mCurrentRouteName
                : String.format(Locale.getDefault(), getString(R.string.route_save_default_name),
                new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(new Date()));
        input.setText(defaultName);
        input.setHint(R.string.route_save_hint);
        input.setSelection(defaultName.length());

        new AlertDialog.Builder(this)
                .setTitle(R.string.route_save_title)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        GoUtils.DisplayToast(this, getString(R.string.app_error_input_null));
                        return;
                    }
                    final List<RoutePoint> pointsSnapshot = new ArrayList<>(mRoutePoints);
                    final double dist = RouteEngine.totalDistanceMeters(pointsSnapshot);
                    final long existingId = mCurrentRouteId;
                    final double speedSnapshot = mSpeedMps;
                    final RouteLoopMode loopModeSnapshot = mLoopMode;
                    final RouteLibraryRepository repository = mRouteRepository;
                    AppExecutors.io(() -> {
                        long savedId = repository.saveOrUpdateRoute(
                                existingId, name, pointsSnapshot, dist, speedSnapshot, loopModeSnapshot);
                        AppExecutors.main(() -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (savedId > 0) {
                                mCurrentRouteId = savedId;
                                mCurrentRouteName = name;
                                GoUtils.DisplayToast(this, getString(R.string.route_save_success));
                            } else {
                                GoUtils.DisplayToast(this, getString(R.string.route_save_error));
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showRouteLibraryDialog() {
        final RouteLibraryRepository repository = mRouteRepository;
        AppExecutors.io(() -> {
            final List<RouteRecord> records = repository.getAllRoutes();
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                showRouteLibraryDialog(records);
            });
        });
    }

    private void showRouteLibraryDialog(final List<RouteRecord> records) {
        if (records.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.route_library_title)
                    .setMessage(R.string.route_library_empty)
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return;
        }

        ArrayAdapter<RouteRecord> adapter = new ArrayAdapter<RouteRecord>(
                this, R.layout.route_list_item, R.id.route_item_name, records) {
            @NonNull
            @Override
            public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                RouteRecord record = getItem(position);
                if (record != null) {
                    TextView nameView = view.findViewById(R.id.route_item_name);
                    TextView metaView = view.findViewById(R.id.route_item_meta);
                    TextView timeView = view.findViewById(R.id.route_item_time);
                    nameView.setText(record.getName());
                    metaView.setText(String.format(
                            Locale.getDefault(),
                            "%s · %d个节点 · %s · %.1f m/s",
                            formatDistance(record.getDistanceMeters()),
                            record.getPoints().size(),
                            formatLoopModeLabel(record.getLoopMode()),
                            record.getDefaultSpeed()
                    ));
                    timeView.setText(GoUtils.timeStamp2Date(String.valueOf(record.getUpdatedAt())));
                }
                return view;
            }
        };

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.route_library_title)
                .setAdapter(adapter, (d, which) -> {
                    if (isRouteSessionActive()) {
                        GoUtils.DisplayToast(this, getString(R.string.route_editing_locked));
                        return;
                    }
                    RouteRecord chosen = records.get(which);
                    mCurrentRouteId = chosen.getId();
                    mCurrentRouteName = chosen.getName();
                    mRoutePoints.clear();
                    mRoutePoints.addAll(chosen.getPoints());
                    mCrosshairStarted = !mRoutePoints.isEmpty();
                    mSpeedMps = RouteEngine.normalizeSpeedMps(chosen.getDefaultSpeed());
                    mLoopMode = chosen.getLoopMode();
                    renderRouteOnMap();
                    updateUiState();
                    RoutePoint first = mRoutePoints.get(0);
                    mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newLatLngZoom(
                            new LatLng(first.getBdLat(), first.getBdLng()), 17.0f));
                    GoUtils.DisplayToast(this, getString(R.string.route_loaded, chosen.getName()));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .create();

        dialog.getListView().setOnItemLongClickListener((parent, view, position, id) -> {
            RouteRecord target = records.get(position);
            dialog.dismiss();
            showRouteItemActionDialog(target);
            return true;
        });
        dialog.show();
    }

    private void showRouteItemActionDialog(RouteRecord record) {
        String[] actions = {getString(R.string.route_rename), getString(R.string.route_delete)};
        new AlertDialog.Builder(this)
                .setTitle(record.getName())
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showRenameRouteDialog(record);
                    } else {
                        new AlertDialog.Builder(this)
                                .setMessage(getString(R.string.route_delete_confirm, record.getName()))
                                .setPositiveButton(android.R.string.ok, (d, w) -> {
                                    final RouteLibraryRepository repository = mRouteRepository;
                                    final long targetId = record.getId();
                                    AppExecutors.io(() -> {
                                        boolean deleted = repository.deleteRoute(targetId);
                                        AppExecutors.main(() -> {
                                            if (isFinishing() || isDestroyed()) {
                                                return;
                                            }
                                            if (deleted) {
                                                if (mCurrentRouteId == targetId) {
                                                    mCurrentRouteId = -1;
                                                    mCurrentRouteName = null;
                                                }
                                                GoUtils.DisplayToast(this, getString(R.string.route_deleted));
                                            }
                                        });
                                    });
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    }
                })
                .show();
    }

    private void showRenameRouteDialog(RouteRecord record) {
        final EditText input = new EditText(this);
        input.setText(record.getName());
        input.setSelection(record.getName().length());
        new AlertDialog.Builder(this)
                .setTitle(R.string.route_rename)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (TextUtils.isEmpty(newName)) {
                        GoUtils.DisplayToast(this, getString(R.string.app_error_input_null));
                        return;
                    }
                    final RouteLibraryRepository repository = mRouteRepository;
                    final long targetId = record.getId();
                    AppExecutors.io(() -> {
                        boolean renamed = repository.renameRoute(targetId, newName);
                        AppExecutors.main(() -> {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            if (renamed) {
                                if (mCurrentRouteId == targetId) {
                                    mCurrentRouteName = newName;
                                }
                                GoUtils.DisplayToast(this, getString(R.string.route_renamed));
                            }
                        });
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!ServiceGo.isServiceRunning()) {
            resetRouteUiToIdle();
            return;
        }
        if (!mServiceBound) {
            if (mRepository != null) {
                mRepository.connect();
            }
        } else if (mRepository != null) {
            applySessionSnapshot(mRepository.getLatestSnapshot());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mMapView.onResume();
    }

    @Override
    protected void onPause() {
        mMapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        // 页面停止时取消未执行的启动意图，避免返回页面后误自动开始轨迹
        mPendingStartRoute = false;
        if (mRepository != null) {
            mRepository.disconnect();
        }
        mServiceBound = false;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (mRepository != null) {
            mRepository.removeListener(mRepositoryListener);
            mRepository.disconnect();
        }
        if (mLocClient != null) {
            mLocClient.stop();
        }
        if (mBaiduMap != null) {
            mBaiduMap.setMyLocationEnabled(false);
        }
        if (mMapView != null) {
            mMapView.onDestroy();
        }
        super.onDestroy();
    }
}
