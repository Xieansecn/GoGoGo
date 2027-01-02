package com.yingsuo.joystick;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SimpleAdapter;
import android.widget.TextView;
import android.widget.SearchView;

import androidx.preference.PreferenceManager;

import com.baidu.mapapi.map.BaiduMap;
import com.baidu.mapapi.map.MapPoi;
import com.baidu.mapapi.map.MapStatus;
import com.baidu.mapapi.map.MapStatusUpdateFactory;
import com.baidu.mapapi.map.MapView;
import com.baidu.mapapi.map.MarkerOptions;
import com.baidu.mapapi.map.MyLocationData;
import com.baidu.mapapi.map.PolylineOptions;
import com.baidu.mapapi.model.LatLng;
import com.baidu.mapapi.search.sug.SuggestionSearch;
import com.baidu.mapapi.search.sug.SuggestionSearchOption;
import com.yingsuo.database.HistoryRepository;
import com.yingsuo.gogogo.HistoryActivity;
import com.yingsuo.gogogo.MainActivity;
import com.yingsuo.gogogo.R;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.utils.AppExecutors;
import com.yingsuo.utils.GoUtils;
import com.yingsuo.utils.MapUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class JoyStick extends View {
    private static final int WINDOW_TYPE_JOYSTICK = 0;
    private static final int WINDOW_TYPE_MAP = 1;
    private static final int WINDOW_TYPE_HISTORY = 2;
    private static final int SPEED_PRESET_WALK = 0;
    private static final int SPEED_PRESET_RUN = 1;
    private static final int SPEED_PRESET_BIKE = 2;

    private final Context mContext;
    private WindowManager.LayoutParams mWindowParamCurrent;
    private WindowManager mWindowManager;
    private int mCurWin = WINDOW_TYPE_JOYSTICK;
    private final LayoutInflater inflater;
    private int mManualSpeedPreset = SPEED_PRESET_WALK;
    private boolean isWalk;
    private ImageButton btnWalk;
    private boolean isRun;
    private ImageButton btnRun;
    private boolean isBike;
    private ImageButton btnBike;
    private JoyStickClickListener mListener;

    private View mJoystickLayout;
    private RockerView mRockerView;
    private ButtonView mButtonView;
    private final Handler mMainHandler = new Handler(Looper.getMainLooper());
    private boolean isMove;
    private double mSpeed = 1.2;
    private double mAltitude = 55.0;
    private double mAngle = 0;
    private double mR = 0;
    private double disLng = 0;
    private double disLat = 0;
    private final SharedPreferences sharedPreferences;
    private boolean isRouteMode = false;
    private final List<LatLng> mRouteBdPoints = new ArrayList<>();
    private float mCurBearing = 0f;
    private long mLastMapUpdateMs = 0L;
    private FrameLayout mHistoryLayout;
    private final List<Map<String, Object>> mAllRecord = new ArrayList<> ();
    private TextView noRecordText;
    private TextView mHistoryTips;
    private SearchView mHistorySearchView;
    private ListView mRecordListView;
    private FrameLayout mMapLayout;
    private MapView mMapView;
    private BaiduMap mBaiduMap;
    private LatLng mCurMapLngLat;
    private LatLng mMarkMapLngLat;
    private SuggestionSearch mSuggestionSearch;
    private boolean mDestroyed = false;
    private ListView mSearchList;
    private LinearLayout mSearchLayout;

    public JoyStick(Context context) {
        super(context);
        this.mContext = context;

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);

        initWindowManager();

        inflater = LayoutInflater.from(mContext);

        if (inflater != null) {
            initJoyStickView();

            initJoyStickMapView();

            initHistoryView();
        }
    }

    public JoyStick(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        this.mContext = context;

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);

        initWindowManager();

        inflater = LayoutInflater.from(mContext);

        if (inflater != null) {
            initJoyStickView();

            initJoyStickMapView();

            initHistoryView();
        }
    }

    public JoyStick(Context context, AttributeSet attrs) {
        super(context, attrs);
        this.mContext = context;

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);

        initWindowManager();

        inflater = LayoutInflater.from(mContext);

        if (inflater != null) {
            initJoyStickView();

            initJoyStickMapView();

            initHistoryView();
        }
    }

    public void setCurrentPosition(double lng, double lat, double alt) {
        double[] lngLat = MapUtils.wgs2bd09(lng, lat);
        mCurMapLngLat = new LatLng(lngLat[1], lngLat[0]);
        mAltitude = alt;

        resetBaiduMap();
    }

    public void show() {
        if (mDestroyed) {
            return;
        }
        switch (mCurWin) {
            case WINDOW_TYPE_MAP:
                if (mJoystickLayout.getParent() != null) {
                    mWindowManager.removeView(mJoystickLayout);
                }
                if (mHistoryLayout.getParent() != null) {
                    mWindowManager.removeView(mHistoryLayout);
                }
                if (mMapLayout.getParent() == null) {
                    resetBaiduMap();
                    mWindowManager.addView(mMapLayout, mWindowParamCurrent);
                }
                break;
            case WINDOW_TYPE_HISTORY:
                if (mMapLayout.getParent() != null) {
                    mWindowManager.removeView(mMapLayout);
                }
                if (mJoystickLayout.getParent() != null) {
                    mWindowManager.removeView(mJoystickLayout);
                }
                refreshHistoryData();
                if (mHistoryLayout.getParent() == null) {
                    mWindowManager.addView(mHistoryLayout, mWindowParamCurrent);
                }
                break;
            case WINDOW_TYPE_JOYSTICK:
                if (mMapLayout.getParent() != null) {
                    mWindowManager.removeView(mMapLayout);
                }
                if (mHistoryLayout.getParent() != null) {
                    mWindowManager.removeView(mHistoryLayout);
                }
                if (mJoystickLayout.getParent() == null) {
                    mWindowManager.addView(mJoystickLayout, mWindowParamCurrent);
                }
                break;
        }
    }

    public void hide() {
        if (mDestroyed) {
            return;
        }
        if (mMapLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mMapLayout);
        }

        if (mJoystickLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mJoystickLayout);
        }

        if (mHistoryLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mHistoryLayout);
        }
    }

    public void destroy() {
        if (mDestroyed) {
            return;
        }
        mDestroyed = true;
        mMainHandler.removeCallbacksAndMessages(null);
        mListener = null;
        mRouteBdPoints.clear();
        if (mSuggestionSearch != null) {
            mSuggestionSearch.destroy();
            mSuggestionSearch = null;
        }
        if (mMapLayout != null && mMapLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mMapLayout);
        }

        if (mJoystickLayout != null && mJoystickLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mJoystickLayout);
        }

        if (mHistoryLayout != null && mHistoryLayout.getParent() != null) {
            mWindowManager.removeViewImmediate(mHistoryLayout);
        }

        if (mBaiduMap != null) {
            mBaiduMap.setMyLocationEnabled(false);
        }
        if (mMapView != null) {
            mMapView.onDestroy();
        }
    }

    public void setListener(JoyStickClickListener mListener) {
        this.mListener = mListener;
    }

    private void initWindowManager() {
        mWindowManager = (WindowManager) mContext.getSystemService(Context.WINDOW_SERVICE);
        mWindowParamCurrent = new WindowManager.LayoutParams();
        mWindowParamCurrent.type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        mWindowParamCurrent.format = PixelFormat.RGBA_8888;
        mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        mWindowParamCurrent.gravity = Gravity.START | Gravity.TOP;
        mWindowParamCurrent.width = WindowManager.LayoutParams.WRAP_CONTENT;
        mWindowParamCurrent.height = WindowManager.LayoutParams.WRAP_CONTENT;
        mWindowParamCurrent.x = 300;
        mWindowParamCurrent.y = 300;
    }

    @SuppressLint("InflateParams")
    private void initJoyStickView() {
        try {
            mSpeed = Double.parseDouble(sharedPreferences.getString("setting_walk", getResources().getString(R.string.setting_walk_default)));
        } catch (NumberFormatException e) {
            mSpeed = 1.2;
        }
        mJoystickLayout = inflater.inflate(R.layout.joystick, null);

        mJoystickLayout.setOnTouchListener(new JoyStickOnTouchListener());

        ImageButton btnPosition = mJoystickLayout.findViewById(R.id.joystick_position);
        btnPosition.setOnClickListener(v -> {
            if (mMapLayout.getParent() == null) {
                mCurWin = WINDOW_TYPE_MAP;
                show();
            }
        });

        ImageButton btnHistory = mJoystickLayout.findViewById(R.id.joystick_history);
        btnHistory.setOnClickListener(v -> {
            if (mHistoryLayout.getParent() == null) {
                mCurWin = WINDOW_TYPE_HISTORY;
                show();
            }
        });

        btnWalk = mJoystickLayout.findViewById(R.id.joystick_walk);
        btnWalk.setOnClickListener(v -> {
            if (!isWalk) {
                mManualSpeedPreset = SPEED_PRESET_WALK;
                setSpeedPreset(true, false, false);
                mSpeed = getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2);
                if (mListener != null) {
                    mListener.onSpeedChanged(mSpeed);
                }
            }
        });
        setSpeedPreset(true, false, false);
        btnRun = mJoystickLayout.findViewById(R.id.joystick_run);
        btnRun.setOnClickListener(v -> {
            if (!isRun) {
                mManualSpeedPreset = SPEED_PRESET_RUN;
                setSpeedPreset(false, true, false);
                mSpeed = getConfiguredSpeed("setting_run", R.string.setting_run_default, 3.6);
                if (mListener != null) {
                    mListener.onSpeedChanged(mSpeed);
                }
            }
        });
        btnBike = mJoystickLayout.findViewById(R.id.joystick_bike);
        btnBike.setOnClickListener(v -> {
            if (!isBike) {
                mManualSpeedPreset = SPEED_PRESET_BIKE;
                setSpeedPreset(false, false, true);
                mSpeed = getConfiguredSpeed("setting_bike", R.string.setting_bike_default, 10.0);
                if (mListener != null) {
                    mListener.onSpeedChanged(mSpeed);
                }
            }
        });
        mRockerView = mJoystickLayout.findViewById(R.id.joystick_rocker);
        mRockerView.setListener(this::processDirection);
        mRockerView.setRouteTogglePauseListener(this::toggleRoutePause);

        mButtonView = mJoystickLayout.findViewById(R.id.joystick_button);
        mButtonView.setListener(this::processDirection);
        mButtonView.setRouteTogglePauseListener(this::toggleRoutePause);

        if (sharedPreferences.getString("setting_joystick_type", "0").equals("0")) {
            mRockerView.setVisibility(VISIBLE);
            mButtonView.setVisibility(GONE);
        } else {
            mRockerView.setVisibility(GONE);
            mButtonView.setVisibility(VISIBLE);
        }
    }

    private double getConfiguredSpeed(String key, int defaultResId, double fallback) {
        try {
            return Double.parseDouble(sharedPreferences.getString(key, getResources().getString(defaultResId)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void setSpeedPreset(boolean walk, boolean run, boolean bike) {
        int accent = getResources().getColor(R.color.colorAccent, mContext.getTheme());
        int normal = getResources().getColor(R.color.black, mContext.getTheme());
        isWalk = walk;
        isRun = run;
        isBike = bike;
        if (btnWalk != null) {
            btnWalk.setColorFilter(walk ? accent : normal);
        }
        if (btnRun != null) {
            btnRun.setColorFilter(run ? accent : normal);
        }
        if (btnBike != null) {
            btnBike.setColorFilter(bike ? accent : normal);
        }
    }

    public void syncSpeedSelection(double speed) {
        mSpeed = speed;
        double walkSpeed = getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2);
        double runSpeed = getConfiguredSpeed("setting_run", R.string.setting_run_default, 3.6);
        double bikeSpeed = getConfiguredSpeed("setting_bike", R.string.setting_bike_default, 10.0);
        if (Math.abs(speed - walkSpeed) < 0.05) {
            setSpeedPreset(true, false, false);
        } else if (Math.abs(speed - runSpeed) < 0.05) {
            setSpeedPreset(false, true, false);
        } else if (Math.abs(speed - bikeSpeed) < 0.05) {
            setSpeedPreset(false, false, true);
        } else {
            setSpeedPreset(false, false, false);
        }
    }

    private void restoreManualSpeedPreset() {
        switch (mManualSpeedPreset) {
            case SPEED_PRESET_RUN:
                setSpeedPreset(false, true, false);
                mSpeed = getConfiguredSpeed("setting_run", R.string.setting_run_default, 3.6);
                break;
            case SPEED_PRESET_BIKE:
                setSpeedPreset(false, false, true);
                mSpeed = getConfiguredSpeed("setting_bike", R.string.setting_bike_default, 10.0);
                break;
            case SPEED_PRESET_WALK:
            default:
                setSpeedPreset(true, false, false);
                mSpeed = getConfiguredSpeed("setting_walk", R.string.setting_walk_default, 1.2);
                break;
        }
    }

    public void setRouteMode(boolean enabled, List<RoutePoint> routePoints) {
        this.isRouteMode = enabled;
        mRouteBdPoints.clear();
        if (enabled && routePoints != null) {
            for (RoutePoint point : routePoints) {
                mRouteBdPoints.add(new LatLng(point.getBdLat(), point.getBdLng()));
            }
        }
        if (enabled) {
            isMove = false;
            if (mCurWin == WINDOW_TYPE_HISTORY) {
                mCurWin = WINDOW_TYPE_JOYSTICK;
                mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
                if (mHistorySearchView != null) {
                    mHistorySearchView.setQuery("", false);
                    mHistorySearchView.clearFocus();
                    mHistorySearchView.onActionViewCollapsed();
                }
                if (mHistoryTips != null) {
                    mHistoryTips.setVisibility(VISIBLE);
                }
                if (mHistoryLayout != null && mHistoryLayout.getParent() != null) {
                    show();
                }
            }
        } else {
            restoreManualSpeedPreset();
        }
        if (mRockerView != null) {
            mRockerView.setRouteMode(enabled);
        }
        if (mButtonView != null) {
            mButtonView.setRouteMode(enabled);
        }
        if (mMapLayout != null && mMapLayout.getParent() != null) {
            resetBaiduMap();
        }
    }

    public void updateRouteState(double wgsLng, double wgsLat, double alt, float bearing, boolean moving) {
        double[] lngLat = MapUtils.wgs2bd09(wgsLng, wgsLat);
        mCurMapLngLat = new LatLng(lngLat[1], lngLat[0]);
        mAltitude = alt;
        mCurBearing = bearing;

        if (mRockerView != null) {
            mRockerView.updateRouteDirection(bearing, moving);
        }
        if (mButtonView != null) {
            mButtonView.updateRouteState(moving);
        }

        if (mMapLayout != null && mMapLayout.getParent() != null) {
            long now = System.currentTimeMillis();
            if (now - mLastMapUpdateMs >= 300) {
                mLastMapUpdateMs = now;
                updateRouteMapPositionOnly();
            }
        }
    }

    private void toggleRoutePause() {
        if (isRouteMode && mListener != null) {
            mListener.onRouteTogglePause();
        }
    }

    private void processDirection(boolean auto, double angle, double r) {
        if (isRouteMode || mDestroyed) {
            return;
        }
        mAngle = angle;
        mR = r;
        if (r <= 0) {
            isMove = false;
            publishMotionVector(0.0, 0.0);
            return;
        }
        isMove = true;
        publishMotionVector(
                Math.cos(mAngle * 2 * Math.PI / 360) * mR,
                Math.sin(mAngle * 2 * Math.PI / 360) * mR);
    }

    private void publishMotionVector(double dirLng, double dirLat) {
        if (mListener != null) {
            mListener.onMoveInfo(mSpeed, dirLng, dirLat, 90.0F - mAngle);
        }
    }

    private class JoyStickOnTouchListener implements OnTouchListener {
        private int x;
        private int y;

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    x = (int) event.getRawX();
                    y = (int) event.getRawY();
                    break;
                case MotionEvent.ACTION_MOVE:
                    int nowX = (int) event.getRawX();
                    int nowY = (int) event.getRawY();
                    int movedX = nowX - x;
                    int movedY = nowY - y;
                    x = nowX;
                    y = nowY;

                    mWindowParamCurrent.x += movedX;
                    mWindowParamCurrent.y += movedY;
                    mWindowManager.updateViewLayout(view, mWindowParamCurrent);
                    break;
                case MotionEvent.ACTION_UP:
                    view.performClick();
                    break;
                default:
                    break;
            }
            return false;
        }
    }

    public interface JoyStickClickListener {
        void onMoveInfo(double speed, double disLng, double disLat, double angle);
        void onPositionInfo(double lng, double lat, double alt);
        void onSpeedChanged(double speed);
        void onRouteTogglePause();
    }


    @SuppressLint({"InflateParams", "ClickableViewAccessibility"})
    private void initJoyStickMapView() {
        mMapLayout = (FrameLayout)inflater.inflate(R.layout.joystick_map, null);
        mMapLayout.setOnTouchListener(new JoyStickOnTouchListener());

        mSearchList = mMapLayout.findViewById(R.id.map_search_list_view);
        mSearchLayout = mMapLayout.findViewById(R.id.map_search_linear);
        mSuggestionSearch = SuggestionSearch.newInstance();
        mSuggestionSearch.setOnGetSuggestionResultListener(suggestionResult -> {
            if (suggestionResult == null || suggestionResult.getAllSuggestions() == null) {
                GoUtils.DisplayToast(mContext,getResources().getString(R.string.app_search_null));
            } else {
                List<Map<String, Object>> data = new ArrayList<>();
                int retCnt = suggestionResult.getAllSuggestions().size();

                for (int i = 0; i < retCnt; i++) {
                    if (suggestionResult.getAllSuggestions().get(i).pt == null) {
                        continue;
                    }

                    Map<String, Object> poiItem = new HashMap<>();
                    poiItem.put(MainActivity.POI_NAME, suggestionResult.getAllSuggestions().get(i).key);
                    poiItem.put(MainActivity.POI_ADDRESS, suggestionResult.getAllSuggestions().get(i).city + " " + suggestionResult.getAllSuggestions().get(i).district);
                    poiItem.put(MainActivity.POI_LONGITUDE, "" + suggestionResult.getAllSuggestions().get(i).pt.longitude);
                    poiItem.put(MainActivity.POI_LATITUDE, "" + suggestionResult.getAllSuggestions().get(i).pt.latitude);
                    data.add(poiItem);
                }

                SimpleAdapter simAdapt = new SimpleAdapter(
                        mContext,
                        data,
                        R.layout.search_poi_item,
                        new String[] {MainActivity.POI_NAME, MainActivity.POI_ADDRESS, MainActivity.POI_LONGITUDE, MainActivity.POI_LATITUDE},
                        new int[] {R.id.poi_name, R.id.poi_address, R.id.poi_longitude, R.id.poi_latitude});
                mSearchList.setAdapter(simAdapt);
                mSearchLayout.setVisibility(View.VISIBLE);
            }
        });
        mSearchList.setOnItemClickListener((parent, view, position, id) -> {
            mSearchLayout.setVisibility(View.GONE);

            String lng = ((TextView) view.findViewById(R.id.poi_longitude)).getText().toString();
            String lat = ((TextView) view.findViewById(R.id.poi_latitude)).getText().toString();
            markBaiduMap(new LatLng(Double.parseDouble(lat), Double.parseDouble(lng)));
        });

        TextView tips = mMapLayout.findViewById(R.id.joystick_map_tips);
        SearchView mSearchView = mMapLayout.findViewById(R.id.joystick_map_searchView);
        mSearchView.setOnSearchClickListener(v -> {
            tips.setVisibility(GONE);

            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);
        });
        mSearchView.setOnCloseListener(() -> {
            tips.setVisibility(VISIBLE);
            mSearchLayout.setVisibility(GONE);

            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);

            return false;
        });
        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (newText != null && newText.length() > 0) {
                    try {
                        mSuggestionSearch.requestSuggestion((new SuggestionSearchOption())
                                .keyword(newText)
                                .city(MainActivity.mCurrentCity)
                        );
                    } catch (Exception e) {
                        GoUtils.DisplayToast(mContext,getResources().getString(R.string.app_error_search));
                        e.printStackTrace();
                    }
                } else {
                    mSearchLayout.setVisibility(GONE);
                }

                return true;
            }
        });

        ImageButton btnGo = mMapLayout.findViewById(R.id.btnGo);
        btnGo.setOnClickListener(v -> {
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mMapLayout, mWindowParamCurrent);

            tips.setVisibility(VISIBLE);
            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();

            if (isRouteMode) {
                GoUtils.DisplayToast(mContext, getResources().getString(R.string.route_running_lock_tips));
                return;
            }
            if (mMarkMapLngLat == null) {
                GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_error_location));
            } else {
                if (mCurMapLngLat != mMarkMapLngLat) {
                    mCurMapLngLat = mMarkMapLngLat;
                    mMarkMapLngLat = null;

                    double[] lngLat = MapUtils.bd2wgs(mCurMapLngLat.longitude, mCurMapLngLat.latitude);
                    mListener.onPositionInfo(lngLat[0], lngLat[1], mAltitude);

                    resetBaiduMap();

                    GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_location_ok));
                }
            }
        });
        btnGo.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));

        ImageButton btnClose = mMapLayout.findViewById(R.id.map_close);
        btnClose.setOnClickListener(v -> {
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

            tips.setVisibility(VISIBLE);
            mSearchLayout.setVisibility(GONE);
            mSearchView.clearFocus();
            mSearchView.onActionViewCollapsed();

            mCurWin = WINDOW_TYPE_JOYSTICK;
            show();
        });

        ImageButton btnBack = mMapLayout.findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> resetBaiduMap());
        btnBack.setColorFilter(getResources().getColor(R.color.colorAccent, mContext.getTheme()));

        initBaiduMap();
    }

    private void initBaiduMap() {
        mMapView = mMapLayout.findViewById(R.id.map_joystick);
        mMapView.showZoomControls(false);
        mBaiduMap = mMapView.getMap();
        mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
        mBaiduMap.setMyLocationEnabled(true);

        mBaiduMap.setOnMapTouchListener(event -> {

        });

        mBaiduMap.setOnMapClickListener(new BaiduMap.OnMapClickListener() {
            @Override
            public void onMapClick(LatLng point) {
                markBaiduMap(point);
            }

            @Override
            public void onMapPoiClick(MapPoi poi) {
                markBaiduMap(poi.getPosition());
            }
        });

        mBaiduMap.setOnMapLongClickListener(new BaiduMap.OnMapLongClickListener() {
            @Override
            public void onMapLongClick(LatLng point) {
                markBaiduMap(point);
            }
        });

        mBaiduMap.setOnMapDoubleClickListener(new BaiduMap.OnMapDoubleClickListener() {
            @Override
            public void onMapDoubleClick(LatLng point) {
                markBaiduMap(point);
            }
        });
    }

    private void resetBaiduMap() {
        if (mBaiduMap == null || mCurMapLngLat == null) {
            return;
        }
        mBaiduMap.clear();

        if (isRouteMode && mRouteBdPoints.size() >= 2) {
            PolylineOptions polylineOptions = new PolylineOptions()
                    .width(8)
                    .color(0xFF1E88E5)
                    .points(mRouteBdPoints);
            mBaiduMap.addOverlay(polylineOptions);
        }

        MyLocationData locData = new MyLocationData.Builder()
                .latitude(mCurMapLngLat.latitude)
                .longitude(mCurMapLngLat.longitude)
                .direction(isRouteMode ? mCurBearing : 0f)
                .build();
        mBaiduMap.setMyLocationData(locData);

        MapStatus.Builder builder = new MapStatus.Builder();
        builder.target(mCurMapLngLat).zoom(18.0f);
        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
    }

    private void updateRouteMapPositionOnly() {
        if (mBaiduMap == null || mCurMapLngLat == null) {
            return;
        }
        MyLocationData locData = new MyLocationData.Builder()
                .latitude(mCurMapLngLat.latitude)
                .longitude(mCurMapLngLat.longitude)
                .direction(mCurBearing)
                .build();
        mBaiduMap.setMyLocationData(locData);
    }

    private void markBaiduMap(LatLng latLng) {
        if (isRouteMode) {
            GoUtils.DisplayToast(mContext, getResources().getString(R.string.route_running_lock_tips));
            return;
        }
        mMarkMapLngLat = latLng;

        mBaiduMap.clear();
        com.baidu.mapapi.map.BitmapDescriptor indicator = MainActivity.getMapIndicator(mContext);
        if (indicator != null) {
            MarkerOptions ooA = new MarkerOptions().position(latLng).icon(indicator);
            mBaiduMap.addOverlay(ooA);
        }

        MapStatus.Builder builder = new MapStatus.Builder();
        builder.target(latLng).zoom(18.0f);
        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
    }


    @SuppressLint({"InflateParams", "ClickableViewAccessibility"})
    private void initHistoryView() {
        mHistoryLayout = (FrameLayout)inflater.inflate(R.layout.joystick_history, null);
        mHistoryLayout.setOnTouchListener(new JoyStickOnTouchListener());

        mHistoryTips = mHistoryLayout.findViewById(R.id.joystick_his_tips);
        mHistorySearchView = mHistoryLayout.findViewById(R.id.joystick_his_searchView);
        mHistorySearchView.setOnSearchClickListener(v -> {
            mHistoryTips.setVisibility(GONE);

            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);
        });
        mHistorySearchView.setOnCloseListener(() -> {
            mHistoryTips.setVisibility(VISIBLE);

            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);

            return false;
        });
        mHistorySearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (TextUtils.isEmpty(newText)) {
                    showHistory(mAllRecord);
                } else {
                    List<Map<String, Object>> searchRet = new ArrayList<>();
                    for (int i = 0; i < mAllRecord.size(); i++) {
                        if (matchesRecord(mAllRecord.get(i), newText)) {
                            searchRet.add(mAllRecord.get(i));
                        }
                    }

                    if (searchRet.size() > 0) {
                        showHistory(searchRet);
                    } else {
                        GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_search_null));
                        showHistory(mAllRecord);
                    }
                }

                return false;
            }
        });

        noRecordText = mHistoryLayout.findViewById(R.id.joystick_his_record_no_textview);
        mRecordListView = mHistoryLayout.findViewById(R.id.joystick_his_record_list_view);
        mRecordListView.setOnItemClickListener((adapterView, view, i, l) -> {
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            mWindowManager.updateViewLayout(mHistoryLayout, mWindowParamCurrent);

            mHistorySearchView.setQuery("", false);
            mHistorySearchView.clearFocus();
            mHistorySearchView.onActionViewCollapsed();
            mHistoryTips.setVisibility(VISIBLE);

            Object rawRecord = adapterView.getItemAtPosition(i);
            if (!(rawRecord instanceof Map)) {
                return;
            }
            Map<?, ?> selected = (Map<?, ?>) rawRecord;
            double bdLng;
            double bdLat;
            double wgsLng;
            double wgsLat;
            try {
                bdLng = ((Number) selected.get(HistoryActivity.KEY_BD09_LNG_VALUE)).doubleValue();
                bdLat = ((Number) selected.get(HistoryActivity.KEY_BD09_LAT_VALUE)).doubleValue();
                wgsLng = ((Number) selected.get(HistoryActivity.KEY_WGS_LNG_VALUE)).doubleValue();
                wgsLat = ((Number) selected.get(HistoryActivity.KEY_WGS_LAT_VALUE)).doubleValue();
            } catch (RuntimeException e) {
                GoUtils.DisplayToast(mContext, getResources().getString(R.string.app_error_location));
                return;
            }

            if (sharedPreferences.getBoolean("setting_random_offset", false)) {
                double lonMaxOffset = getConfiguredSpeed("setting_lon_max_offset", R.string.setting_random_offset_default, 10.0);
                double latMaxOffset = getConfiguredSpeed("setting_lat_max_offset", R.string.setting_random_offset_default, 10.0);
                double randomLonOffset = (Math.random() * 2 - 1) * lonMaxOffset;
                double randomLatOffset = (Math.random() * 2 - 1) * latMaxOffset;
                bdLng += randomLonOffset / 111320;
                bdLat += randomLatOffset / 110574;

                String offsetMessage = String.format(Locale.US, "经度偏移: %.2f米\n纬度偏移: %.2f米", randomLonOffset, randomLatOffset);
                GoUtils.DisplayToast(mContext, offsetMessage);

                double[] offsetWgs = MapUtils.bd2wgs(bdLng, bdLat);
                wgsLng = offsetWgs[0];
                wgsLat = offsetWgs[1];
            }

            mCurMapLngLat = new LatLng(bdLat, bdLng);

            boolean wasRouteMode = isRouteMode;
            if (mListener != null) {
                mListener.onPositionInfo(wgsLng, wgsLat, mAltitude);
            }

            GoUtils.DisplayToast(mContext, getResources().getString(
                    wasRouteMode ? R.string.route_single_mock_stopped : R.string.app_location_ok));
        });

        refreshHistoryData();

        ImageButton btnClose = mHistoryLayout.findViewById(R.id.joystick_his_close);
        btnClose.setOnClickListener(v -> {
            mWindowParamCurrent.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;

            mHistorySearchView.setQuery("", false);
            mHistorySearchView.clearFocus();
            mHistorySearchView.onActionViewCollapsed();
            mHistoryTips.setVisibility(VISIBLE);

            mCurWin = WINDOW_TYPE_JOYSTICK;
            show();
        });
    }

    private void refreshHistoryData() {
        if (mDestroyed) {
            return;
        }
        AppExecutors.io(() -> {
            final List<Map<String, Object>> loaded = fetchAllRecord();
            AppExecutors.main(() -> {
                if (mDestroyed) {
                    return;
                }
                mAllRecord.clear();
                mAllRecord.addAll(loaded);
                showHistory(mAllRecord);
            });
        });
    }

    private static boolean matchesRecord(Map<String, Object> item, String query) {
        if (item == null || query == null) {
            return false;
        }
        String needle = query.toLowerCase(Locale.getDefault());
        Object[] keys = new Object[]{
                HistoryActivity.KEY_LOCATION,
                HistoryActivity.KEY_TIME,
                HistoryActivity.KEY_LNG_LAT_WGS,
                HistoryActivity.KEY_LNG_LAT_CUSTOM
        };
        for (Object key : keys) {
            Object value = item.get(key);
            if (value != null && value.toString().toLowerCase(Locale.getDefault()).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private List<Map<String, Object>> fetchAllRecord() {
        List<Map<String, Object>> records = new ArrayList<>();
        try {
            HistoryRepository repository = new HistoryRepository(mContext.getApplicationContext());
            for (HistoryRepository.Record record : repository.getAllRecords()) {
                BigDecimal bigDecimalLongitude = BigDecimal.valueOf(record.wgsLng);
                BigDecimal bigDecimalLatitude = BigDecimal.valueOf(record.wgsLat);
                BigDecimal bigDecimalBDLongitude = BigDecimal.valueOf(record.bdLng);
                BigDecimal bigDecimalBDLatitude = BigDecimal.valueOf(record.bdLat);
                double doubleLongitude = bigDecimalLongitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                double doubleLatitude = bigDecimalLatitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                double doubleBDLongitude = bigDecimalBDLongitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                double doubleBDLatitude = bigDecimalBDLatitude.setScale(11, RoundingMode.HALF_UP).doubleValue();
                Map<String, Object> item = new HashMap<>();
                item.put(HistoryActivity.KEY_ID, Integer.toString(record.id));
                item.put(HistoryActivity.KEY_LOCATION, record.name);
                item.put(HistoryActivity.KEY_TIME, GoUtils.timeStamp2Date(Long.toString(record.timestampSeconds)));
                item.put(HistoryActivity.KEY_LNG_LAT_WGS, "[经度:" + doubleLongitude + " 纬度:" + doubleLatitude + "]");
                item.put(HistoryActivity.KEY_LNG_LAT_CUSTOM, "[经度:" + doubleBDLongitude + " 纬度:" + doubleBDLatitude + "]");
                item.put(HistoryActivity.KEY_WGS_LNG_VALUE, record.wgsLng);
                item.put(HistoryActivity.KEY_WGS_LAT_VALUE, record.wgsLat);
                item.put(HistoryActivity.KEY_BD09_LNG_VALUE, record.bdLng);
                item.put(HistoryActivity.KEY_BD09_LAT_VALUE, record.bdLat);
                records.add(item);
            }
        } catch (Exception e) {
            Log.e("JOYSTICK", "ERROR - fetchAllRecord", e);
        }
        return records;
    }

    private void showHistory(List<Map<String, Object>> list) {
        if (mDestroyed) {
            return;
        }
        if (list.size() == 0) {
            mRecordListView.setVisibility(View.GONE);
            noRecordText.setVisibility(View.VISIBLE);
        } else {
            noRecordText.setVisibility(View.GONE);
            mRecordListView.setVisibility(View.VISIBLE);

            try {
                SimpleAdapter simAdapt = new SimpleAdapter(
                        mContext,
                        list,
                        R.layout.history_item,
                        new String[]{HistoryActivity.KEY_ID, HistoryActivity.KEY_LOCATION, HistoryActivity.KEY_TIME, HistoryActivity.KEY_LNG_LAT_WGS, HistoryActivity.KEY_LNG_LAT_CUSTOM},
                        new int[]{R.id.LocationID, R.id.LocationText, R.id.TimeText, R.id.WGSLatLngText, R.id.BDLatLngText});
                mRecordListView.setAdapter(simAdapt);
            } catch (Exception e) {
                Log.e("JOYSTICK", "ERROR - showHistory");
            }
        }
    }
}