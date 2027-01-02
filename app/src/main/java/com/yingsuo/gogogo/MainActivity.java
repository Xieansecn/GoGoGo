package com.yingsuo.gogogo;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SimpleAdapter;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.GravityCompat;
import androidx.drawerlayout.widget.DrawerLayout;
import androidx.preference.PreferenceManager;

import com.baidu.location.BDAbstractLocationListener;
import com.baidu.location.BDLocation;
import com.baidu.location.LocationClient;
import com.baidu.location.LocationClientOption;
import com.baidu.mapapi.map.BaiduMap;
import com.baidu.mapapi.map.BitmapDescriptor;
import com.baidu.mapapi.map.BitmapDescriptorFactory;
import com.baidu.mapapi.map.InfoWindow;
import com.baidu.mapapi.map.MapPoi;
import com.baidu.mapapi.map.MapStatus;
import com.baidu.mapapi.map.MapStatusUpdate;
import com.baidu.mapapi.map.MapStatusUpdateFactory;
import com.baidu.mapapi.map.MapView;
import com.baidu.mapapi.map.MarkerOptions;
import com.baidu.mapapi.map.MyLocationConfiguration;
import com.baidu.mapapi.map.MyLocationData;
import com.baidu.mapapi.model.LatLng;
import com.baidu.mapapi.search.core.SearchResult;
import com.baidu.mapapi.search.geocode.GeoCodeResult;
import com.baidu.mapapi.search.geocode.GeoCoder;
import com.baidu.mapapi.search.geocode.OnGetGeoCoderResultListener;
import com.baidu.mapapi.search.geocode.ReverseGeoCodeOption;
import com.baidu.mapapi.search.geocode.ReverseGeoCodeResult;
import com.baidu.mapapi.search.sug.SuggestionResult;
import com.baidu.mapapi.search.sug.SuggestionSearch;
import com.baidu.mapapi.search.sug.SuggestionSearchOption;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.navigation.NavigationView;
import com.google.android.material.snackbar.Snackbar;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.yingsuo.service.MockSessionSnapshot;
import com.yingsuo.service.SimulationClientRepository;
import com.yingsuo.service.ProviderHealth;
import com.yingsuo.service.ServiceGo;
import com.yingsuo.database.HistoryRepository;
import com.yingsuo.database.room.LegacyDataMigrator;
import com.yingsuo.database.SearchHistoryRepository;
import com.yingsuo.database.DataBaseHistorySearch;
import com.yingsuo.utils.AppExecutors;
import com.yingsuo.utils.DigestUtils;
import com.yingsuo.utils.GeoPoint;
import com.yingsuo.utils.UpdateVersion;
import com.yingsuo.utils.ShareUtils;
import com.yingsuo.utils.CompatUtils;
import com.yingsuo.utils.GoUtils;
import com.yingsuo.utils.MapUtils;

import com.elvishew.xlog.XLog;

import io.noties.markwon.Markwon;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class MainActivity extends BaseActivity implements SensorEventListener {
    public static final String LAT_MSG_ID = "LAT_VALUE";
    public static final String LNG_MSG_ID = "LNG_VALUE";
    public static final String ALT_MSG_ID = "ALT_VALUE";

    public static final String POI_NAME = "POI_NAME";
    public static final String POI_ADDRESS = "POI_ADDRESS";
    public static final String POI_LONGITUDE = "POI_LONGITUDE";
    public static final String POI_LATITUDE = "POI_LATITUDE";

    private static final String UPDATE_GITHUB_OWNER = "xieansecn";
    private static final String UPDATE_GITHUB_REPO = "GoGoGo";
    private static final String UPDATE_API_URL =
            "https://api.github.com/repos/" + UPDATE_GITHUB_OWNER + "/" + UPDATE_GITHUB_REPO + "/releases/latest";

    private OkHttpClient mOkHttpClient;
    private SharedPreferences sharedPreferences;

    private static volatile BitmapDescriptor sMapIndicator;

    /**
     * 延迟获取地图标记图标：必须在百度地图 SDK 初始化完成后才能创建 BitmapDescriptor，
     * 避免类加载早于协议同意/SDK 初始化时拿到 null 导致 MarkerOptions.icon(null) 崩溃。
     */
    public static BitmapDescriptor getMapIndicator(Context context) {
        BitmapDescriptor descriptor = sMapIndicator;
        if (descriptor == null) {
            synchronized (MainActivity.class) {
                if (sMapIndicator == null) {
                    BitmapDescriptor created = null;
                    try {
                        created = BitmapDescriptorFactory.fromResource(R.drawable.icon_gcoding);
                    } catch (RuntimeException ignored) {
                    }
                    if (created == null && context != null) {
                        Bitmap bitmap = BitmapFactory.decodeResource(
                                context.getApplicationContext().getResources(), R.drawable.icon_gcoding);
                        if (bitmap != null) {
                            try {
                                created = BitmapDescriptorFactory.fromBitmap(bitmap);
                            } catch (RuntimeException ignored) {
                            }
                        }
                    }
                    sMapIndicator = created;
                }
                descriptor = sMapIndicator;
            }
        }
        return descriptor;
    }
    public static String mCurrentCity = null;
    private MapView mMapView;
    private BaiduMap mBaiduMap = null;
    private LatLng mMarkLatLngMap = new LatLng(36.547743718042415, 117.07018449827267);
    private String mMarkName = null;
    private GeoCoder mGeoCoder;
    private SensorManager mSensorManager;
    private Sensor mSensorAccelerometer;
    private Sensor mSensorMagnetic;
    private float[] mAccValues = new float[3];
    private float[] mMagValues = new float[3];
    private final float[] mR = new float[9];
    private final float[] mDirectionValues = new float[3];
    private LocationClient mLocClient = null;
    private double mCurrentLat = 0.0;
    private double mCurrentLon = 0.0;
    private float mCurrentDirection = 0.0f;
    private boolean isFirstLoc = true;
    private SimulationClientRepository mRepository;
    private boolean mServiceBound = false;
    private MockSessionSnapshot mLatestSnapshot;
    private ActivityResultLauncher<Intent> mHistoryLauncher;
    private FloatingActionButton mButtonStart;
    private SearchHistoryRepository mSearchHistoryRepository;
    private SearchView searchView;
    private ListView mSearchList;
    private LinearLayout mSearchLayout;
    private ListView mSearchHistoryList;
    private LinearLayout mHistoryLayout;
    private MenuItem searchItem;
    private SuggestionSearch mSuggestionSearch;
    private DownloadManager mDownloadManager = null;
    private long mDownloadId;
    private BroadcastReceiver mDownloadBdRcv;
    private String mUpdateFilename;
    private String mUpdateSha256Url;
    private UpdateRepository mUpdateRepository;
    private ProviderHealth.Status mLastNotifiedProviderHealth = ProviderHealth.Status.HEALTHY;

    private final SimulationClientRepository.Listener mRepositoryListener = new SimulationClientRepository.Listener() {
        @Override
        public void onConnectionStateChanged(@NonNull SimulationClientRepository.ConnectionState state) {
            boolean connected = state == SimulationClientRepository.ConnectionState.CONNECTED;
            boolean wasConnected = mServiceBound;
            mServiceBound = connected;
            if (connected) {
                applySessionSnapshot(mRepository.getLatestSnapshot());
            } else if (wasConnected) {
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
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        DrawerLayout drawer = findViewById(R.id.drawer_layout);
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, drawer, toolbar, R.string.nav_drawer_open, R.string.nav_drawer_close);
        drawer.addDrawerListener(toggle);
        toggle.syncState();

        XLog.i("MainActivity: onCreate");

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);
        mOkHttpClient = new OkHttpClient();
        mUpdateRepository = new UpdateRepository(this);

        mHistoryLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Intent data = result.getData();
                        String name = data.getStringExtra(HistoryActivity.EXTRA_LOCATION_NAME);
                        String bd09Lng = data.getStringExtra(HistoryActivity.EXTRA_BD09_LNG);
                        String bd09Lat = data.getStringExtra(HistoryActivity.EXTRA_BD09_LAT);
                        if (!showLocation(name, bd09Lng, bd09Lat)) {
                            GoUtils.DisplayToast(this, getResources().getString(R.string.history_error_location));
                        }
                    }
                }
        );

        initNavigationView();

        initMap();

        initMapLocation();

        initMapButton();

        initGoBtn();

        mRepository = new SimulationClientRepository(getApplicationContext());
        mRepository.addListener(mRepositoryListener);

        initStoreHistory();

        initSearchView();

        initUpdateVersion();

        if (sharedPreferences.getBoolean("setting_update_check", true)) {
            checkUpdateVersion(false);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (ServiceGo.isServiceRunning()) {
            if (!mServiceBound) {
                if (mRepository != null) {
                    mRepository.connect();
                }
            } else if (mRepository != null) {
                applySessionSnapshot(mRepository.getLatestSnapshot());
            }
        } else {
            applySessionSnapshot(null);
        }
        maybeInstallCompletedUpdate();
    }

    private void maybeInstallCompletedUpdate() {
        if (mUpdateRepository == null || mDownloadManager == null) {
            return;
        }
        if (mUpdateRepository.getState() != UpdateRepository.State.DOWNLOADING) {
            return;
        }
        long downloadId = mUpdateRepository.getDownloadId();
        if (downloadId > 0L && isDownloadSuccessful(downloadId)) {
            installNewVersion();
        }
    }

    @Override
    protected void onPause() {
        XLog.i("MainActivity: onPause");
        if (mMapView != null) {
            mMapView.onPause();
        }
        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        XLog.i("MainActivity: onResume");
        if (mMapView != null) {
            mMapView.onResume();
        }
        if (mSensorManager != null) {
            if (mSensorAccelerometer != null) {
                mSensorManager.registerListener(this, mSensorAccelerometer, SensorManager.SENSOR_DELAY_UI);
            }
            if (mSensorMagnetic != null) {
                mSensorManager.registerListener(this, mSensorMagnetic, SensorManager.SENSOR_DELAY_UI);
            }
        }
        showLegacyMigrationNotice();
        super.onResume();
    }

    private void showLegacyMigrationNotice() {
        int skipped = LegacyDataMigrator.consumeSkippedRoutesNotice(this);
        if (skipped > 0) {
            GoUtils.DisplayToast(this, getString(R.string.legacy_migration_skipped_routes, skipped));
        }
    }

    @Override
    protected void onStop() {
        XLog.i("MainActivity: onStop");
        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
        }
        if (mRepository != null) {
            mRepository.disconnect();
        }
        mServiceBound = false;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        XLog.i("MainActivity: onDestroy");

        if (mRepository != null) {
            mRepository.removeListener(mRepositoryListener);
            mRepository.disconnect();
        }
        mServiceBound = false;
        if (mDownloadBdRcv != null) {
            try {
                unregisterReceiver(mDownloadBdRcv);
            } catch (IllegalArgumentException ignored) {
            }
            mDownloadBdRcv = null;
        }

        if (mSensorManager != null) {
            mSensorManager.unregisterListener(this);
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

        if (mSuggestionSearch != null) {
            mSuggestionSearch.destroy();
        }
        if (mOkHttpClient != null) {
            mOkHttpClient.dispatcher().cancelAll();
        }

        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(false);
    }

    @Override
    public boolean onCreateOptionsMenu(final Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        searchItem = menu.findItem(R.id.action_search);
        searchItem.setOnActionExpandListener(new  MenuItem.OnActionExpandListener() {
            @Override
            public boolean onMenuItemActionCollapse(MenuItem item) {
                mSearchLayout.setVisibility(View.INVISIBLE);
                mHistoryLayout.setVisibility(View.INVISIBLE);
                return true;
            }
            @Override
            public boolean onMenuItemActionExpand(MenuItem item) {
                mSearchLayout.setVisibility(View.INVISIBLE);
                refreshSearchHistoryList();
                return true;
            }
        });

        searchView = (SearchView) searchItem.getActionView();
        searchView.setIconified(false);
        searchView.onActionViewExpanded();
        searchView.setIconifiedByDefault(true);
        searchView.setSubmitButtonEnabled(false);
        searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                try {
                    mSuggestionSearch.requestSuggestion((new SuggestionSearchOption())
                            .keyword(query)
                            .city(mCurrentCity)
                    );
                    final SearchHistoryRepository repository = mSearchHistoryRepository;
                    if (repository != null) {
                        AppExecutors.io(() -> repository.saveKeyword(query));
                    }
                    mBaiduMap.clear();
                    mSearchLayout.setVisibility(View.INVISIBLE);
                } catch (Exception e) {
                    GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.app_error_search));
                    XLog.d(getResources().getString(R.string.app_error_search));
                }

                return true;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                mHistoryLayout.setVisibility(View.INVISIBLE);

                if (newText != null && !newText.isEmpty()) {
                    try {
                        mSuggestionSearch.requestSuggestion((new SuggestionSearchOption())
                                .keyword(newText)
                                .city(mCurrentCity)
                        );
                    } catch (Exception e) {
                        GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.app_error_search));
                        XLog.d(getResources().getString(R.string.app_error_search));
                    }
                }

                return true;
            }
        });

        ImageView closeButton = searchView.findViewById(androidx.appcompat.R.id.search_close_btn);
        closeButton.setOnClickListener(v -> {
            EditText et = findViewById(androidx.appcompat.R.id.search_src_text);
            et.setText("");
            searchView.setQuery("", false);
            mSearchLayout.setVisibility(View.INVISIBLE);
            refreshSearchHistoryList();
        });

        return true;
    }

    @Override
    public void onSensorChanged(SensorEvent sensorEvent) {
        if(sensorEvent.sensor.getType() == Sensor.TYPE_ACCELEROMETER){
            mAccValues = sensorEvent.values;
        }
        else if(sensorEvent.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD){
            mMagValues = sensorEvent.values;
        }

        SensorManager.getRotationMatrix(mR, null, mAccValues, mMagValues);
        SensorManager.getOrientation(mR, mDirectionValues);
        mCurrentDirection = (float) Math.toDegrees(mDirectionValues[0]);
        if (mCurrentDirection < 0) {
            mCurrentDirection += 360;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int i) {

    }

    private void initNavigationView() {
        NavigationView mNavigationView = findViewById(R.id.nav_view);
        mNavigationView.setNavigationItemSelectedListener(item -> {
            int id = item.getItemId();

            if (id == R.id.nav_history) {
                Intent intent = new Intent(MainActivity.this, HistoryActivity.class);
                mHistoryLauncher.launch(intent);
            } else if (id == R.id.nav_route) {
                Intent intent = new Intent(MainActivity.this, RouteActivity.class);
                startActivity(intent);
            } else if (id == R.id.nav_settings) {
                Intent intent = new Intent(MainActivity.this, SettingsActivity.class);
                startActivity(intent);
            } else if (id == R.id.nav_dev) {
                if (!GoUtils.isDeveloperOptionsEnabled(this)) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_dev));
                } else {
                    try {
                        Intent intent = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
                        startActivity(intent);
                    } catch (Exception e) {
                        GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_dev));
                    }
                }
            } else if (id == R.id.nav_update) {
                checkUpdateVersion(true);
            } else if (id == R.id.nav_feedback) {
                File file = new File(getExternalFilesDir("Logs"), GoApplication.LOG_FILE_NAME);
                ShareUtils.shareFile(this, file, item.getTitle().toString());
            } else if (id == R.id.nav_contact) {
                Uri uri = Uri.parse("https://github.com/Xieansecn/GoGoGo/issues");
                Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                startActivity(intent);
            }

            DrawerLayout drawer = findViewById(R.id.drawer_layout);
            drawer.closeDrawer(GravityCompat.START);

            return true;
        });

        View headerView = mNavigationView.getHeaderView(0);
        TextView app_version = headerView.findViewById(R.id.app_version);
        app_version.setText(GoUtils.getVersionName(this));
    }

    private void initMap() {
        mMapView = findViewById(R.id.bdMapView);
        mMapView.showZoomControls(false);
        mBaiduMap = mMapView.getMap();
        mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
        mBaiduMap.setMyLocationEnabled(true);
        mBaiduMap.setOnMapTouchListener(event -> {

        });
        mBaiduMap.setOnMapClickListener(new BaiduMap.OnMapClickListener() {
            @Override
            public void onMapClick(LatLng point) {
                mMarkLatLngMap = point;
                markMap();
            }
            @Override
            public void onMapPoiClick(MapPoi poi) {
                mMarkLatLngMap = poi.getPosition();
                markMap();
            }
        });
        mBaiduMap.setOnMapLongClickListener(new BaiduMap.OnMapLongClickListener() {
            @Override
            public void onMapLongClick(LatLng point) {
                mMarkLatLngMap = point;
                markMap();
                mGeoCoder.reverseGeoCode(new ReverseGeoCodeOption().location(point));
            }
        });
        mBaiduMap.setOnMapDoubleClickListener(new BaiduMap.OnMapDoubleClickListener() {
            @Override
            public void onMapDoubleClick(LatLng point) {
                mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomIn());
            }
        });

        View poiView = View.inflate(MainActivity.this, R.layout.location_poi_info, null);
        TextView poiAddress = poiView.findViewById(R.id.poi_address);
        TextView poiLongitude = poiView.findViewById(R.id.poi_longitude);
        TextView poiLatitude = poiView.findViewById(R.id.poi_latitude);
        ImageButton ibSave = poiView.findViewById(R.id.poi_save);
        ibSave.setOnClickListener(v -> {
            recordCurrentLocation(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_location_save));
        });
        ImageButton ibCopy = poiView.findViewById(R.id.poi_copy);
        ibCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData mClipData = ClipData.newPlainText("Label", mMarkLatLngMap.toString());
            cm.setPrimaryClip(mClipData);

            GoUtils.DisplayToast(this,  getResources().getString(R.string.app_location_copy));
        });
        ImageButton ibShare = poiView.findViewById(R.id.poi_share);
        ibShare.setOnClickListener(v -> ShareUtils.shareText(MainActivity.this, "分享位置", poiLongitude.getText()+","+poiLatitude.getText()));
        ImageButton ibFly = poiView.findViewById(R.id.poi_fly);
        ibFly.setOnClickListener(this::doGoLocation);
        mGeoCoder = GeoCoder.newInstance();
        mGeoCoder.setOnGetGeoCodeResultListener(new OnGetGeoCoderResultListener() {
            @Override
            public void onGetGeoCodeResult(GeoCodeResult geoCodeResult) {
                XLog.i("正向地理编码结果已返回");
            }

            @Override
            public void onGetReverseGeoCodeResult(ReverseGeoCodeResult reverseGeoCodeResult) {
                if (reverseGeoCodeResult == null || reverseGeoCodeResult.error != SearchResult.ERRORNO.NO_ERROR) {
                    XLog.i("逆地理位置失败!");
                } else {
                    mMarkName = String.valueOf(reverseGeoCodeResult.getAddress());
                    poiLatitude.setText(String.valueOf(reverseGeoCodeResult.getLocation().latitude));
                    poiLongitude.setText(String.valueOf(reverseGeoCodeResult.getLocation().longitude));
                    poiAddress.setText(reverseGeoCodeResult.getAddress());
                    final InfoWindow mInfoWindow = new InfoWindow(poiView, reverseGeoCodeResult.getLocation(), -100);
                    mBaiduMap.showInfoWindow(mInfoWindow);
                }
            }
        });

        mSensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (mSensorManager != null) {
            mSensorAccelerometer = mSensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if (mSensorAccelerometer != null) {
                mSensorManager.registerListener(this, mSensorAccelerometer, SensorManager.SENSOR_DELAY_UI);
            }
            mSensorMagnetic = mSensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
            if (mSensorMagnetic != null) {
                mSensorManager.registerListener(this, mSensorMagnetic, SensorManager.SENSOR_DELAY_UI);
            }
        }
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

                    mCurrentCity = bdLocation.getCity();
                    mCurrentLat = bdLocation.getLatitude();
                    mCurrentLon = bdLocation.getLongitude();
                    MyLocationData locData = new MyLocationData.Builder()
                            .accuracy(bdLocation.getRadius())
                            .direction(mCurrentDirection)
                            .latitude(bdLocation.getLatitude())
                            .longitude(bdLocation.getLongitude()).build();
                    mBaiduMap.setMyLocationData(locData);
                    MyLocationConfiguration configuration = new MyLocationConfiguration(MyLocationConfiguration.LocationMode.NORMAL, true, null);
                    mBaiduMap.setMyLocationConfiguration(configuration);

                    int err = bdLocation.getLocType();
                    if (err == BDLocation.TypeCriteriaException || err == BDLocation.TypeNetWorkException) {
                        mLocClient.requestLocation();
                    } else {
                        if (isFirstLoc) {
                            isFirstLoc = false;
                            mMarkLatLngMap = new LatLng(bdLocation.getLatitude(), bdLocation.getLongitude());
                            MapStatus.Builder builder = new MapStatus.Builder();
                            builder.target(mMarkLatLngMap).zoom(18.0f);
                            mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));

                            XLog.i("首次定位已完成");
                        }
                    }
                }
                @Override
                public void onLocDiagnosticMessage(int locType, int diagnosticType, String diagnosticMessage) {
                    XLog.i("Baidu ERROR: " + locType + "-" + diagnosticType + "-" + diagnosticMessage);
                }
            });
            LocationClientOption locationOption = getLocationClientOption();
            mLocClient.setLocOption(locationOption);
            mLocClient.start();
        } catch (Exception e) {
            XLog.e("ERROR: initMapLocation");
        }
    }

    @NonNull
    private static LocationClientOption getLocationClientOption() {
        LocationClientOption locationOption = new LocationClientOption();
        locationOption.setLocationMode(LocationClientOption.LocationMode.Hight_Accuracy);
        locationOption.setCoorType("bd09ll");
        locationOption.setScanSpan(1000);
        locationOption.setIsNeedAddress(true);
        locationOption.setNeedDeviceDirect(false);
        locationOption.setLocationNotify(true);
        locationOption.setIgnoreKillProcess(true);
        locationOption.setIsNeedLocationDescribe(false);
        locationOption.setIsNeedLocationPoiList(false);
        locationOption.SetIgnoreCacheException(true);
        locationOption.setOpenGnss(true);
        locationOption.setIsNeedAltitude(false);
        return locationOption;
    }

    private void initMapButton() {
        RadioGroup mGroupMapType = this.findViewById(R.id.RadioGroupMapType);
        mGroupMapType.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.mapNormal) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_NORMAL);
            }

            if (checkedId == R.id.mapSatellite) {
                mBaiduMap.setMapType(BaiduMap.MAP_TYPE_SATELLITE);
            }
        });

        ImageButton curPosBtn = this.findViewById(R.id.cur_position);
        curPosBtn.setOnClickListener(v -> resetMap());

        ImageButton zoomInBtn = this.findViewById(R.id.zoom_in);
        zoomInBtn.setOnClickListener(v -> mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomIn()));

        ImageButton zoomOutBtn = this.findViewById(R.id.zoom_out);
        zoomOutBtn.setOnClickListener(v -> mBaiduMap.animateMapStatus(MapStatusUpdateFactory.zoomOut()));

        ImageButton inputPosBtn = this.findViewById(R.id.input_pos);
        inputPosBtn.setOnClickListener(v -> {
            AlertDialog dialog;
            AlertDialog.Builder builder = new AlertDialog.Builder(MainActivity.this);
            builder.setTitle("请输入经度和纬度");
            View view = LayoutInflater.from(MainActivity.this).inflate(R.layout.location_input, null);
            builder.setView(view);
            dialog = builder.show();

            EditText dialog_lng = view.findViewById(R.id.joystick_longitude);
            EditText dialog_lat = view.findViewById(R.id.joystick_latitude);
            RadioButton rbBD = view.findViewById(R.id.pos_type_bd);

            Button btnGo = view.findViewById(R.id.input_position_ok);
            btnGo.setOnClickListener(v2 -> {
                String dialog_lng_str = dialog_lng.getText().toString();
                String dialog_lat_str = dialog_lat.getText().toString();

                GeoPoint.ParseResult parseResult = GeoPoint.parse(dialog_lng_str, dialog_lat_str);
                switch (parseResult.getError()) {
                    case NONE:
                        break;
                    case LONGITUDE_OUT_OF_RANGE:
                        GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.app_error_longitude));
                        return;
                    case LATITUDE_OUT_OF_RANGE:
                        GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.app_error_latitude));
                        return;
                    case INVALID_NUMBER:
                    default:
                        GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.app_error_input));
                        return;
                }

                GeoPoint wgsPoint = parseResult.getPoint();
                if (rbBD.isChecked()) {
                    mMarkLatLngMap = new LatLng(wgsPoint.getLatitude(), wgsPoint.getLongitude());
                } else {
                    double[] bdLonLat = MapUtils.wgs2bd09(wgsPoint);
                    mMarkLatLngMap = new LatLng(bdLonLat[1], bdLonLat[0]);
                }
                mMarkName = "手动输入的坐标";

                markMap();

                MapStatusUpdate mapstatusupdate = MapStatusUpdateFactory.newLatLng(mMarkLatLngMap);
                mBaiduMap.setMapStatus(mapstatusupdate);

                dialog.dismiss();
            });

            Button btnCancel = view.findViewById(R.id.input_position_cancel);
            btnCancel.setOnClickListener(v1 -> dialog.dismiss());
        });
    }

    private void markMap() {
        if (mMarkLatLngMap != null) {
            mBaiduMap.clear();
            BitmapDescriptor indicator = getMapIndicator(this);
            if (indicator != null) {
                MarkerOptions ooA = new MarkerOptions().position(mMarkLatLngMap).icon(indicator);
                mBaiduMap.addOverlay(ooA);
            }
        }
    }

    private void resetMap() {
        mBaiduMap.clear();
        mMarkLatLngMap = null;

        MyLocationData locData = new MyLocationData.Builder()
                .latitude(mCurrentLat)
                .longitude(mCurrentLon)
                .direction(mCurrentDirection)
                .build();
        mBaiduMap.setMyLocationData(locData);

        MapStatus.Builder builder = new MapStatus.Builder();
        builder.target(new LatLng(mCurrentLat, mCurrentLon)).zoom(18.0f);
        mBaiduMap.animateMapStatus(MapStatusUpdateFactory.newMapStatus(builder.build()));
    }

    private boolean showLocation(String name, String bd09Longitude, String bd09Latitude) {
        boolean ret = true;

        try {
            if (!TextUtils.isEmpty(bd09Longitude) && !TextUtils.isEmpty(bd09Latitude)) {
                mMarkName = name;
                mMarkLatLngMap = new LatLng(Double.parseDouble(bd09Latitude), Double.parseDouble(bd09Longitude));
                mBaiduMap.clear();
                BitmapDescriptor indicator = getMapIndicator(this);
                if (indicator != null) {
                    MarkerOptions ooA = new MarkerOptions().position(mMarkLatLngMap).icon(indicator);
                    mBaiduMap.addOverlay(ooA);
                }
                MapStatusUpdate mapstatusupdate = MapStatusUpdateFactory.newLatLng(mMarkLatLngMap);
                mBaiduMap.setMapStatus(mapstatusupdate);
            } else {
                ret = false;
            }
        } catch (Exception e) {
            ret = false;
            XLog.e("ERROR: showHistoryLocation");
        }

        return ret;
    }

    private void initGoBtn() {
        mButtonStart = findViewById(R.id.faBtnStart);
        mButtonStart.setOnClickListener(this::doGoLocation);
    }

    private void applySessionSnapshot(MockSessionSnapshot snapshot) {
        mLatestSnapshot = snapshot;
        ProviderHealth.Status health = snapshot != null
                ? snapshot.getProviderHealthStatus() : ProviderHealth.Status.HEALTHY;
        if (health != mLastNotifiedProviderHealth) {
            mLastNotifiedProviderHealth = health;
            if (health == ProviderHealth.Status.DEGRADED) {
                Snackbar.make(findViewById(android.R.id.content),
                        getString(R.string.note_provider_degraded), Snackbar.LENGTH_LONG).show();
            } else if (health == ProviderHealth.Status.FAILED) {
                Snackbar.make(findViewById(android.R.id.content),
                        getString(R.string.note_provider_failed), Snackbar.LENGTH_LONG).show();
            }
        }
        boolean active = snapshot != null && snapshot.isActive();
        if (mButtonStart != null) {
            mButtonStart.setImageResource(active ? R.drawable.ic_fly : R.drawable.ic_position);
        }
    }

    private double parseAltitude() {
        try {
            return Double.parseDouble(sharedPreferences.getString("setting_altitude", "55.0"));
        } catch (NumberFormatException e) {
            return ServiceGo.DEFAULT_ALT;
        }
    }

    private void startGoLocation(double wgsLng, double wgsLat, double alt) {
        Intent serviceGoIntent = new Intent(MainActivity.this, ServiceGo.class);
        serviceGoIntent.putExtra(LNG_MSG_ID, wgsLng);
        serviceGoIntent.putExtra(LAT_MSG_ID, wgsLat);
        serviceGoIntent.putExtra(ALT_MSG_ID, alt);

        startForegroundService(serviceGoIntent);
        if (!mServiceBound && mRepository != null) {
            mRepository.connect();
        }
        XLog.d("startForegroundService: ServiceGo");
    }

    private void stopGoLocation() {
        boolean wasConnected = isServiceConnected();
        if (wasConnected && mRepository != null) {
            mRepository.stopSimulation();
        }
        if (mRepository != null) {
            mRepository.disconnect();
        }
        mServiceBound = false;
        if (!wasConnected) {
            stopService(new Intent(MainActivity.this, ServiceGo.class));
        }
        applySessionSnapshot(null);
    }

    private void doGoLocation(View v) {
        if (!CompatUtils.hasLocationPermission(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_permission));
            return;
        }

        if (!GoUtils.isNetworkAvailable(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_network));
            return;
        }

        if (!GoUtils.isGpsOpened(this)) {
            GoUtils.showEnableGpsDialog(this);
            return;
        }

        // D5：悬浮窗仅用于增强操作，无权限不再阻断后台模拟
        if (!Settings.canDrawOverlays(getApplicationContext())) {
            XLog.w("无悬浮窗权限，将以纯后台方式启动模拟");
        }

        boolean serviceRunning = ServiceGo.isServiceRunning();
        if (serviceRunning && mMarkLatLngMap == null) {
            stopGoLocation();
            Snackbar.make(v, "模拟位置已终止", Snackbar.LENGTH_LONG)
                    .setAction("Action", null).show();
            return;
        }

        if (!serviceRunning && !CompatUtils.isMockLocationAllowed(this)) {
            GoUtils.showEnableMockLocationDialog(this);
            XLog.e("无模拟位置权限!");
            return;
        }

        if (mMarkLatLngMap == null) {
            Snackbar.make(v, "请先点击地图位置或者搜索位置", Snackbar.LENGTH_LONG)
                    .setAction("Action", null).show();
            return;
        }

        boolean wasRouteMode = (mLatestSnapshot != null && mLatestSnapshot.isRouteMode())
                || (isServiceConnected() && isServiceRouteMode());
        double[] latLng = MapUtils.bd2wgs(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
        double alt = parseAltitude();

        if (serviceRunning && isServiceConnected()) {
            mRepository.setPosition(latLng[0], latLng[1], alt);
            Snackbar.make(v,
                    wasRouteMode ? getString(R.string.route_single_mock_stopped) : "已传送到新位置",
                    Snackbar.LENGTH_LONG).setAction("Action", null).show();
        } else {
            startGoLocation(latLng[0], latLng[1], alt);
            if (mButtonStart != null) {
                mButtonStart.setImageResource(R.drawable.ic_fly);
            }
            String tip = wasRouteMode
                    ? getString(R.string.route_single_mock_stopped)
                    : (serviceRunning ? "已传送到新位置" : "模拟位置已启动");
            Snackbar.make(v, tip, Snackbar.LENGTH_LONG)
                    .setAction("Action", null).show();
        }

        recordCurrentLocation(mMarkLatLngMap.longitude, mMarkLatLngMap.latitude);
        mBaiduMap.clear();
        mMarkLatLngMap = null;

        if (GoUtils.isWifiEnabled(MainActivity.this)) {
            GoUtils.showDisableWifiDialog(MainActivity.this);
        }
    }

    private void initStoreHistory() {
        try {
            mSearchHistoryRepository = new SearchHistoryRepository(getApplicationContext());
        } catch (Exception e) {
            XLog.e("ERROR: search history init error");
        }
    }

    private void refreshSearchHistoryList() {
        final SearchHistoryRepository repository = mSearchHistoryRepository;
        if (repository == null) {
            return;
        }
        AppExecutors.io(() -> {
            final List<Map<String, Object>> data;
            try {
                data = repository.getAllAsDisplayMaps();
            } catch (Exception e) {
                XLog.e("ERROR: getSearchHistory");
                return;
            }
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (searchItem == null || !searchItem.isActionViewExpanded()) {
                    return;
                }
                updateSearchHistoryView(data);
            });
        });
    }

    private void updateSearchHistoryView(List<Map<String, Object>> data) {
        if (data == null || data.isEmpty()) {
            mHistoryLayout.setVisibility(View.INVISIBLE);
            return;
        }
        SimpleAdapter simAdapt = new SimpleAdapter(
                MainActivity.this,
                data,
                R.layout.search_item,
                new String[] {DataBaseHistorySearch.DB_COLUMN_KEY,
                        DataBaseHistorySearch.DB_COLUMN_DESCRIPTION,
                        DataBaseHistorySearch.DB_COLUMN_TIMESTAMP,
                        DataBaseHistorySearch.DB_COLUMN_IS_LOCATION,
                        DataBaseHistorySearch.DB_COLUMN_LONGITUDE_CUSTOM,
                        DataBaseHistorySearch.DB_COLUMN_LATITUDE_CUSTOM},
                new int[] {R.id.search_key,
                        R.id.search_description,
                        R.id.search_timestamp,
                        R.id.search_isLoc,
                        R.id.search_longitude,
                        R.id.search_latitude});
        mSearchHistoryList.setAdapter(simAdapt);
        mHistoryLayout.setVisibility(View.VISIBLE);
    }

    private void saveHistoryRecord(String name, double bdLng, double bdLat, double[] wgsLatLng) {
        HistoryRepository repository = new HistoryRepository(getApplicationContext());
        boolean ok = repository.saveLocation(
                wgsLatLng[0], wgsLatLng[1], bdLng, bdLat,
                name, System.currentTimeMillis() / 1000L);
        if (!ok) {
            XLog.e("HistoryRepository: save current location failed");
        }
    }

    private void recordCurrentLocation(double lng, double lat) {
        final String capturedMarkName = mMarkName;
        final String defaultName = getResources().getString(R.string.history_location_default_name);
        final String safeCode = BuildConfig.MAPS_SAFE_CODE;
        final String ak = sharedPreferences.getString("setting_map_key", BuildConfig.MAPS_API_KEY);
        final double[] latLng = MapUtils.bd2wgs(lng, lat);
        String mapApiUrl = "https://api.map.baidu.com/reverse_geocoding/v3/?ak=" + ak + "&output=json&coordtype=bd09ll" + "&location=" + lat + "," + lng + "&mcode=" + safeCode;

        okhttp3.Request request = new okhttp3.Request.Builder().url(mapApiUrl).get().build();
        final Call call = mOkHttpClient.newCall(request);
        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                XLog.e("HTTP: HTTP GET FAILED");
                saveHistoryRecord(capturedMarkName, lng, lat, latLng);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try (ResponseBody responseBody = response.body()) {
                    if (responseBody == null) {
                        saveHistoryRecord(capturedMarkName, lng, lat, latLng);
                        return;
                    }
                    String resp = responseBody.string();
                    String resolvedName;
                    try {
                        JSONObject getRetJson = new JSONObject(resp);
                        if (Integer.parseInt(getRetJson.optString("status", "-1")) == 0) {
                            JSONObject posInfoJson = getRetJson.getJSONObject("result");
                            resolvedName = posInfoJson.getString("formatted_address");
                        } else {
                            String message = getRetJson.optString("message", "");
                            resolvedName = capturedMarkName != null ? capturedMarkName
                                    : (!TextUtils.isEmpty(message) ? message : defaultName);
                        }
                    } catch (JSONException | NumberFormatException e) {
                        XLog.e("JSON: resolve json error");
                        resolvedName = capturedMarkName != null ? capturedMarkName : defaultName;
                    }
                    saveHistoryRecord(resolvedName, lng, lat, latLng);
                } catch (IOException e) {
                    XLog.e("HTTP: read response failed");
                    saveHistoryRecord(capturedMarkName, lng, lat, latLng);
                }
            }
        });
    }

    private void initSearchView() {
        mSearchLayout = findViewById(R.id.search_linear);
        mHistoryLayout = findViewById(R.id.search_history_linear);

        mSearchList = findViewById(R.id.search_list_view);
        mSearchList.setOnItemClickListener((parent, view, position, id) -> {
            Object raw = parent.getItemAtPosition(position);
            if (!(raw instanceof Map)) {
                return;
            }
            Map<?, ?> item = (Map<?, ?>) raw;
            String lng = String.valueOf(item.get(POI_LONGITUDE));
            String lat = String.valueOf(item.get(POI_LATITUDE));
            String poiName = String.valueOf(item.get(POI_NAME));
            String address = String.valueOf(item.get(POI_ADDRESS));
            double bdLng;
            double bdLat;
            try {
                bdLng = Double.parseDouble(lng);
                bdLat = Double.parseDouble(lat);
            } catch (NumberFormatException e) {
                return;
            }
            mMarkName = poiName;
            mMarkLatLngMap = new LatLng(bdLat, bdLng);
            MapStatusUpdate mapstatusupdate = MapStatusUpdateFactory.newLatLng(mMarkLatLngMap);
            mBaiduMap.setMapStatus(mapstatusupdate);

            markMap();

            final double[] latLng = MapUtils.bd2wgs(bdLng, bdLat);
            final SearchHistoryRepository repository = mSearchHistoryRepository;
            if (repository != null) {
                AppExecutors.io(() -> repository.saveLocationResult(
                        poiName, address, bdLng, bdLat, latLng[0], latLng[1]));
            }
            mSearchLayout.setVisibility(View.INVISIBLE);
            searchItem.collapseActionView();
        });
        mSearchHistoryList = findViewById(R.id.search_history_list_view);
        mSearchHistoryList.setOnItemClickListener((parent, view, position, id) -> {
            Object raw = parent.getItemAtPosition(position);
            if (!(raw instanceof Map)) {
                return;
            }
            Map<?, ?> item = (Map<?, ?>) raw;
            String searchDescription = String.valueOf(item.get(DataBaseHistorySearch.DB_COLUMN_DESCRIPTION));
            String searchKey = String.valueOf(item.get(DataBaseHistorySearch.DB_COLUMN_KEY));
            String searchIsLoc = String.valueOf(item.get(DataBaseHistorySearch.DB_COLUMN_IS_LOCATION));

            if ("1".equals(searchIsLoc)) {
                double bdLng;
                double bdLat;
                try {
                    bdLng = Double.parseDouble(String.valueOf(item.get(DataBaseHistorySearch.DB_COLUMN_LONGITUDE_CUSTOM)));
                    bdLat = Double.parseDouble(String.valueOf(item.get(DataBaseHistorySearch.DB_COLUMN_LATITUDE_CUSTOM)));
                } catch (NumberFormatException e) {
                    XLog.e("ERROR: invalid search location coordinates");
                    return;
                }
                mMarkLatLngMap = new LatLng(bdLat, bdLng);
                MapStatusUpdate mapstatusupdate = MapStatusUpdateFactory.newLatLng(mMarkLatLngMap);
                mBaiduMap.setMapStatus(mapstatusupdate);

                markMap();

                final double[] latLng = MapUtils.bd2wgs(bdLng, bdLat);
                final SearchHistoryRepository repository = mSearchHistoryRepository;
                if (repository != null) {
                    AppExecutors.io(() -> repository.saveLocationResult(
                            searchKey, searchDescription, bdLng, bdLat, latLng[0], latLng[1]));
                }
                mHistoryLayout.setVisibility(View.INVISIBLE);
                searchItem.collapseActionView();
            } else if ("0".equals(searchIsLoc)) {
                try {
                    searchView.setQuery(searchKey, true);
                } catch (Exception e) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_search));
                    XLog.e(getResources().getString(R.string.app_error_search));
                }
            } else {
                XLog.e(getResources().getString(R.string.app_error_param));
            }
        });
        mSearchHistoryList.setOnItemLongClickListener((parent, view, position, id) -> {
            Object raw = parent.getItemAtPosition(position);
            if (!(raw instanceof Map)) {
                return false;
            }
            final String searchKey = String.valueOf(((Map<?, ?>) raw).get(DataBaseHistorySearch.DB_COLUMN_KEY));
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("警告")
                    .setMessage("确定要删除该项搜索记录吗?")
                    .setPositiveButton("确定",(dialog, which) -> {
                        final SearchHistoryRepository repository = mSearchHistoryRepository;
                        if (repository == null) {
                            return;
                        }
                        AppExecutors.io(() -> {
                            boolean ok = true;
                            List<Map<String, Object>> data = new ArrayList<>();
                            try {
                                repository.deleteByKeyword(searchKey);
                                data = repository.getAllAsDisplayMaps();
                            } catch (Exception e) {
                                ok = false;
                                XLog.e("ERROR: delete database error");
                            }
                            final boolean deleteOk = ok;
                            final List<Map<String, Object>> result = data;
                            AppExecutors.main(() -> {
                                if (isFinishing() || isDestroyed()) {
                                    return;
                                }
                                if (!deleteOk) {
                                    GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.history_delete_error));
                                    return;
                                }
                                updateSearchHistoryView(result);
                            });
                        });
                    })
                    .setNegativeButton("取消",
                            (dialog, which) -> {
                            })
                    .show();
            return true;
        });
        mSuggestionSearch = SuggestionSearch.newInstance();
        mSuggestionSearch.setOnGetSuggestionResultListener(suggestionResult -> {
            if (suggestionResult == null || suggestionResult.getAllSuggestions() == null) {
                GoUtils.DisplayToast(this,getResources().getString(R.string.app_search_null));
            } else {
                List<Map<String, Object>> data = getMapList(suggestionResult);

                SimpleAdapter simAdapt = new SimpleAdapter(
                        MainActivity.this,
                        data,
                        R.layout.search_poi_item,
                        new String[] {POI_NAME, POI_ADDRESS, POI_LONGITUDE, POI_LATITUDE},
                        new int[] {R.id.poi_name, R.id.poi_address, R.id.poi_longitude, R.id.poi_latitude});
                mSearchList.setAdapter(simAdapt);
                mSearchLayout.setVisibility(View.VISIBLE);
            }
        });
    }

    @NonNull
    private static List<Map<String, Object>> getMapList(SuggestionResult suggestionResult) {
        List<Map<String, Object>> data = new ArrayList<>();
        int retCnt = suggestionResult.getAllSuggestions().size();

        for (int i = 0; i < retCnt; i++) {
            if (suggestionResult.getAllSuggestions().get(i).pt == null) {
                continue;
            }

            Map<String, Object> poiItem = new HashMap<>();
            poiItem.put(POI_NAME, suggestionResult.getAllSuggestions().get(i).key);
            poiItem.put(POI_ADDRESS, suggestionResult.getAllSuggestions().get(i).city + " " + suggestionResult.getAllSuggestions().get(i).district);
            poiItem.put(POI_LONGITUDE, "" + suggestionResult.getAllSuggestions().get(i).pt.longitude);
            poiItem.put(POI_LATITUDE, "" + suggestionResult.getAllSuggestions().get(i).pt.latitude);
            data.add(poiItem);
        }
        return data;
    }

    private void initUpdateVersion() {
        mDownloadManager =(DownloadManager) MainActivity.this.getSystemService(DOWNLOAD_SERVICE);

        mDownloadBdRcv = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) {
                    return;
                }
                long completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L);
                long activeId = mUpdateRepository.getDownloadId();
                if (activeId <= 0L || completedId != activeId) {
                    return;
                }
                if (!isDownloadSuccessful(activeId)) {
                    XLog.e("更新包下载未成功，忽略安装");
                    return;
                }
                installNewVersion();
            }
        };
        // 仅接收系统下载完成广播，不对外导出，外部应用无法伪造触发安装
        CompatUtils.registerReceiverCompat(this, mDownloadBdRcv, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), false);
    }

    private boolean isDownloadSuccessful(long downloadId) {
        if (mDownloadManager == null) {
            return false;
        }
        Cursor cursor = null;
        try {
            cursor = mDownloadManager.query(new DownloadManager.Query().setFilterById(downloadId));
            if (cursor == null || !cursor.moveToFirst()) {
                return false;
            }
            int statusColumn = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
            return statusColumn >= 0 && cursor.getInt(statusColumn) == DownloadManager.STATUS_SUCCESSFUL;
        } catch (Exception e) {
            return false;
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
    }

    private void checkUpdateVersion(boolean result) {
        mUpdateRepository.setState(UpdateRepository.State.CHECKING);
        okhttp3.Request request = new okhttp3.Request.Builder().url(UPDATE_API_URL).get().build();
        final Call call = mOkHttpClient.newCall(request);
        call.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                XLog.i("更新检测失败");
                mUpdateRepository.setState(UpdateRepository.State.ERROR);
                notifyUpdateCheckFailed(result);
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull okhttp3.Response response) throws IOException {
                if (!response.isSuccessful()) {
                    response.close();
                    XLog.e("更新检测 HTTP 状态异常: " + response.code());
                    mUpdateRepository.setState(UpdateRepository.State.ERROR);
                    notifyUpdateCheckFailed(result);
                    return;
                }
                ResponseBody responseBody = response.body();
                if (responseBody == null) {
                    mUpdateRepository.setState(UpdateRepository.State.ERROR);
                    notifyUpdateCheckFailed(result);
                    return;
                }
                String resp;
                try {
                    resp = responseBody.string();
                } finally {
                    responseBody.close();
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    try {
                            JSONObject getRetJson = new JSONObject(resp);
                            String curVersion = GoUtils.getVersionName(MainActivity.this);
                            String tagName = getRetJson.optString("tag_name");
                            String releaseName = getRetJson.optString("name");

                            if (UpdateVersion.isRemoteNewer(curVersion, tagName, releaseName)) {
                                String remoteVersion = UpdateVersion.extractVersionString(tagName);
                                if (remoteVersion == null) {
                                    remoteVersion = UpdateVersion.extractVersionString(releaseName);
                                }
                                if (remoteVersion == null) {
                                    mUpdateRepository.setState(UpdateRepository.State.ERROR);
                                    notifyUpdateCheckFailed(result);
                                    return;
                                }
                                String expectedAssetName = "Go_" + remoteVersion + "_arm64-v8a_release.apk";
                                String expectedShaName = expectedAssetName + ".sha256";
                                JSONArray jsonArray = new JSONArray(getRetJson.getString("assets"));
                                JSONObject apkAsset = null;
                                JSONObject shaAsset = null;
                                int matchCount = 0;
                                int shaMatchCount = 0;
                                for (int i = 0; i < jsonArray.length(); i++) {
                                    JSONObject asset = jsonArray.getJSONObject(i);
                                    if (expectedAssetName.equals(asset.optString("name"))) {
                                        apkAsset = asset;
                                        matchCount++;
                                    } else if (expectedShaName.equals(asset.optString("name"))) {
                                        shaAsset = asset;
                                        shaMatchCount++;
                                    }
                                }
                                if (matchCount != 1 || apkAsset == null || shaMatchCount != 1 || shaAsset == null) {
                                    mUpdateRepository.setState(UpdateRepository.State.ERROR);
                                    XLog.e("未找到唯一匹配的升级包: " + expectedAssetName);
                                    if (result) {
                                        GoUtils.DisplayToast(MainActivity.this,
                                                getResources().getString(R.string.update_asset_invalid));
                                    }
                                    return;
                                }
                                mUpdateRepository.setState(UpdateRepository.State.AVAILABLE);
                                final String downloadUrl = apkAsset.getString("browser_download_url");
                                final String sha256Url = shaAsset.getString("browser_download_url");

                                final android.app.AlertDialog alertDialog = new android.app.AlertDialog.Builder(MainActivity.this).create();
                                alertDialog.show();
                                alertDialog.setCancelable(false);
                                Window window = alertDialog.getWindow();
                                if (window != null) {
                                    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                                    window.setContentView(R.layout.update);
                                    window.setGravity(Gravity.CENTER);
                                    window.setWindowAnimations(R.style.DialogAnimFadeInFadeOut);

                                    TextView updateTitle = window.findViewById(R.id.update_title);
                                    updateTitle.setText(releaseName);
                                    TextView updateTime = window.findViewById(R.id.update_time);
                                    updateTime.setText(getRetJson.getString("created_at"));
                                    TextView updateCommit = window.findViewById(R.id.update_commit);
                                    updateCommit.setText(getRetJson.getString("target_commitish"));

                                    TextView updateContent = window.findViewById(R.id.update_content);
                                    final Markwon markwon = Markwon.create(MainActivity.this);
                                    markwon.setMarkdown(updateContent, getRetJson.getString("body"));

                                    Button updateCancel = window.findViewById(R.id.update_ignore);
                                    updateCancel.setOnClickListener(v -> alertDialog.cancel());

                                    mUpdateFilename = apkAsset.getString("name");
                                    mUpdateSha256Url = sha256Url;

                                    Button updateAgree = window.findViewById(R.id.update_agree);
                                    updateAgree.setOnClickListener(v -> {
                                        alertDialog.cancel();
                                        GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.update_downloading));
                                        downloadNewVersion(downloadUrl);
                                    });
                                }
                            } else {
                                mUpdateRepository.setState(UpdateRepository.State.UP_TO_DATE);
                                if (result) {
                                    GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.update_last));
                                }
                            }
                    } catch (JSONException | RuntimeException e) {
                        XLog.e("ERROR: resolve json");
                        mUpdateRepository.setState(UpdateRepository.State.ERROR);
                        notifyUpdateCheckFailed(result);
                    }
                });
            }
        });
    }

    private void notifyUpdateCheckFailed(boolean userTriggered) {
        if (!userTriggered) {
            return;
        }
        AppExecutors.main(() -> {
            if (!isFinishing() && !isDestroyed()) {
                GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.update_check_failed));
            }
        });
    }

    private void downloadNewVersion(String url) {
        if (mDownloadManager == null) {
            return;
        }

        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setAllowedOverRoaming(false);
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setTitle(GoUtils.getAppName(this));
        request.setDescription("正在下载新版本...");
        request.setMimeType("application/vnd.android.package-archive");

        File file = new File(getExternalFilesDir("Updates"), mUpdateFilename);
        if (file.exists()) {
            if(!file.delete()) {
                return;
            }
        }
        request.setDestinationUri(Uri.fromFile(file));

        mDownloadId = mDownloadManager.enqueue(request);
        mUpdateRepository.saveDownload(mDownloadId, mUpdateFilename, mUpdateSha256Url);
    }

    private void installNewVersion() {
        mDownloadId = mUpdateRepository.getDownloadId();
        mUpdateFilename = mUpdateRepository.getFilename();
        mUpdateSha256Url = mUpdateRepository.getSha256Url();
        if (mDownloadManager == null || mUpdateFilename == null || mDownloadId <= 0L) {
            return;
        }
        Uri downloadFileUri = mDownloadManager.getUriForDownloadedFile(mDownloadId);
        File file = new File(getExternalFilesDir("Updates"), mUpdateFilename);
        if (downloadFileUri == null) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
            intent.addCategory("android.intent.category.DEFAULT");
            startActivity(intent);
            return;
        }
        final Uri uri = downloadFileUri;
        final String sha256Url = mUpdateSha256Url;
        mUpdateRepository.setState(UpdateRepository.State.VERIFYING);
        new Thread(() -> {
            boolean verified = verifyDownloadedApk(file) && verifyApkSha256(file, sha256Url);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!verified) {
                    mUpdateRepository.setState(UpdateRepository.State.ERROR);
                    XLog.e("更新包校验失败，取消安装");
                    GoUtils.DisplayToast(MainActivity.this, getResources().getString(R.string.update_verify_failed));
                    return;
                }
                mUpdateRepository.setState(UpdateRepository.State.READY_TO_INSTALL);
                launchApkInstaller(file, uri);
            });
        }, "apk-verify").start();
    }

    private void launchApkInstaller(File file, Uri downloadFileUri) {
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        install.addCategory("android.intent.category.DEFAULT");
        install.setDataAndType(ShareUtils.getUriFromFile(MainActivity.this, file), "application/vnd.android.package-archive");
        startActivity(install);
    }

    private boolean verifyApkSha256(File apkFile, String sha256Url) {
        if (apkFile == null || !apkFile.exists() || sha256Url == null) {
            return false;
        }
        try {
            okhttp3.Request request = new okhttp3.Request.Builder().url(sha256Url).get().build();
            try (okhttp3.Response response = mOkHttpClient.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    return false;
                }
                String body = response.body().string().trim();
                String expected = body.split("\\s+")[0].toLowerCase(java.util.Locale.US);
                String actual = DigestUtils.sha256Hex(apkFile);
                return expected.length() == 64 && expected.equals(actual);
            }
        } catch (Exception e) {
            return false;
        }
    }

    private boolean verifyDownloadedApk(File apkFile) {
        if (apkFile == null || !apkFile.exists()) {
            return false;
        }
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            int flags = android.os.Build.VERSION.SDK_INT >= 28
                    ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                    : android.content.pm.PackageManager.GET_SIGNATURES;
            android.content.pm.PackageInfo archive = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), flags);
            android.content.pm.PackageInfo self = pm.getPackageInfo(getPackageName(), flags);
            if (archive == null || archive.packageName == null
                    || !getPackageName().equals(archive.packageName)) {
                return false;
            }
            String archiveDigest = signerSha256(archive);
            String selfDigest = signerSha256(self);
            return archiveDigest != null && archiveDigest.equals(selfDigest);
        } catch (Exception e) {
            XLog.e("更新包签名校验异常");
            return false;
        }
    }

    private static String signerSha256(android.content.pm.PackageInfo info) {
        if (info == null) {
            return null;
        }
        android.content.pm.Signature[] signatures;
        if (android.os.Build.VERSION.SDK_INT >= 28 && info.signingInfo != null) {
            signatures = info.signingInfo.getApkContentsSigners();
        } else {
            signatures = info.signatures;
        }
        if (signatures == null || signatures.length == 0) {
            return null;
        }
        return DigestUtils.sha256Hex(signatures[0].toByteArray());
    }
}
