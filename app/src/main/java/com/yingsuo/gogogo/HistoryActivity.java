package com.yingsuo.gogogo;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.SearchView;
import android.widget.TextView;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.preference.PreferenceManager;

import com.yingsuo.database.HistoryRepository;
import com.yingsuo.database.HistoryRetentionPolicy;
import com.yingsuo.database.room.LegacyDataMigrator;
import com.yingsuo.utils.AppExecutors;
import com.yingsuo.utils.GoUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class HistoryActivity extends BaseActivity {
    public static final String KEY_ID = "KEY_ID";
    public static final String KEY_LOCATION = "KEY_LOCATION";
    public static final String KEY_TIME = "KEY_TIME";
    public static final String KEY_LNG_LAT_WGS = "KEY_LNG_LAT_WGS";
    public static final String KEY_LNG_LAT_CUSTOM = "KEY_LNG_LAT_CUSTOM";
    public static final String KEY_WGS_LNG_VALUE = "KEY_WGS_LNG_VALUE";
    public static final String KEY_WGS_LAT_VALUE = "KEY_WGS_LAT_VALUE";
    public static final String KEY_BD09_LNG_VALUE = "KEY_BD09_LNG_VALUE";
    public static final String KEY_BD09_LAT_VALUE = "KEY_BD09_LAT_VALUE";

    public static final String EXTRA_LOCATION_NAME = "extra_location_name";
    public static final String EXTRA_BD09_LNG = "extra_bd09_lng";
    public static final String EXTRA_BD09_LAT = "extra_bd09_lat";

    private ListView mRecordListView;
    private TextView noRecordText;
    private LinearLayout mSearchLayout;
    private HistoryRepository mHistoryRepository;
    private final List<HistoryRepository.Record> mAllRecords = new ArrayList<>();
    private RecordAdapter mAdapter;
    private SharedPreferences sharedPreferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(getResources().getColor(R.color.colorPrimary, this.getTheme()));

        setContentView(R.layout.activity_history);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        sharedPreferences = PreferenceManager.getDefaultSharedPreferences(this);

        initLocationDataBase();

        initSearchView();

        initRecordListView();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_history, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == android.R.id.home) {
            this.finish();
            return true;
        } else if (id == R.id.action_delete) {
            new AlertDialog.Builder(HistoryActivity.this)
                    .setTitle("警告")
                    .setMessage("确定要删除全部历史记录吗?")
                    .setPositiveButton("确定",
                            (dialog, which) -> deleteRecordAndReload(-1, true, true))
                    .setNegativeButton("取消",
                            (dialog, which) -> {
                            })
                    .show();
            return true;
        }

        return super.onOptionsItemSelected(item);
    }

    private void initLocationDataBase() {
        try {
            mHistoryRepository = new HistoryRepository(getApplicationContext());
        } catch (Exception e) {
            Log.e("HistoryActivity", "ERROR - initLocationDataBase");
        }
        reloadRecords(true);
    }

    private long retentionCutoffSeconds() {
        double limits;
        try {
            limits = Double.parseDouble(sharedPreferences.getString(
                    "setting_history_expiration",
                    getResources().getString(R.string.history_expiration)));
        } catch (NumberFormatException | NullPointerException e) {
            limits = HistoryRetentionPolicy.DEFAULT_DAYS;
        }
        return HistoryRetentionPolicy.cutoffTimestampSeconds(System.currentTimeMillis(), limits);
    }

    /**
     * 后台线程执行过期清理与查询，主线程只负责渲染实体列表。
     */
    private void reloadRecords(boolean pruneExpired) {
        final HistoryRepository repository = mHistoryRepository;
        if (repository == null) {
            return;
        }
        final long cutoff = retentionCutoffSeconds();
        AppExecutors.io(() -> {
            List<HistoryRepository.Record> records = new ArrayList<>();
            try {
                if (pruneExpired) {
                    repository.deleteOlderThan(cutoff);
                }
                records = repository.getAllRecords();
            } catch (Exception e) {
                Log.e("HistoryActivity", "ERROR - fetchAllRecord");
            }
            final List<HistoryRepository.Record> loaded = records;
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mAllRecords.clear();
                mAllRecords.addAll(loaded);
                renderRecords(mAllRecords);
                showLegacyMigrationNotice();
            });
        });
    }

    private void showLegacyMigrationNotice() {
        int skipped = LegacyDataMigrator.consumeSkippedRoutesNotice(this);
        if (skipped > 0) {
            GoUtils.DisplayToast(this, getString(R.string.legacy_migration_skipped_routes, skipped));
        }
    }

    private void deleteRecordAndReload(long recordId, boolean deleteAll, boolean showToast) {
        final HistoryRepository repository = mHistoryRepository;
        if (repository == null) {
            return;
        }
        AppExecutors.io(() -> {
            boolean deleted = true;
            List<HistoryRepository.Record> records = new ArrayList<>();
            try {
                if (deleteAll || recordId <= -1) {
                    repository.deleteAll();
                } else {
                    repository.deleteById(recordId);
                }
                records = repository.getAllRecords();
            } catch (Exception e) {
                deleted = false;
                Log.e("HistoryActivity", "ERROR - deleteRecord");
            }
            final boolean deleteOk = deleted;
            final List<HistoryRepository.Record> loaded = records;
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (deleteOk) {
                    if (showToast) {
                        GoUtils.DisplayToast(this, getResources().getString(R.string.history_delete_ok));
                    }
                    mAllRecords.clear();
                    mAllRecords.addAll(loaded);
                    renderRecords(mAllRecords);
                } else {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.history_delete_error));
                }
            });
        });
    }

    private void renameRecordAndReload(long recordId, String newName) {
        final HistoryRepository repository = mHistoryRepository;
        if (repository == null) {
            return;
        }
        AppExecutors.io(() -> {
            List<HistoryRepository.Record> records;
            try {
                repository.updateName(recordId, newName);
                records = repository.getAllRecords();
            } catch (Exception e) {
                Log.e("HistoryActivity", "ERROR - updateName");
                return;
            }
            final List<HistoryRepository.Record> loaded = records;
            AppExecutors.main(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                mAllRecords.clear();
                mAllRecords.addAll(loaded);
                renderRecords(mAllRecords);
            });
        });
    }

    private void initSearchView() {
        SearchView mSearchView = findViewById(R.id.searchView);
        mSearchView.onActionViewExpanded();
        mSearchView.setSubmitButtonEnabled(false);
        mSearchView.setFocusable(false);
        mSearchView.clearFocus();
        mSearchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                if (TextUtils.isEmpty(newText)) {
                    renderRecords(mAllRecords);
                    return false;
                }
                List<HistoryRepository.Record> matched = new ArrayList<>();
                for (HistoryRepository.Record record : mAllRecords) {
                    if (matchesQuery(record, newText)) {
                        matched.add(record);
                    }
                }
                if (!matched.isEmpty()) {
                    renderRecords(matched);
                } else {
                    GoUtils.DisplayToast(HistoryActivity.this, getResources().getString(R.string.history_error_search));
                    renderRecords(mAllRecords);
                }
                return false;
            }
        });
    }

    private boolean matchesQuery(HistoryRepository.Record record, String query) {
        String needle = query.toLowerCase(Locale.getDefault());
        String name = record.name != null ? record.name.toLowerCase(Locale.getDefault()) : "";
        String wgs = String.format(Locale.US, "%.11f %.11f", record.wgsLng, record.wgsLat);
        String bd = String.format(Locale.US, "%.11f %.11f", record.bdLng, record.bdLat);
        String time = GoUtils.timeStamp2Date(Long.toString(record.timestampSeconds));
        return name.contains(needle) || wgs.contains(needle) || bd.contains(needle) || time.contains(needle);
    }

    private void showDeleteDialog(HistoryRepository.Record record) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("警告");
        builder.setMessage("确定要删除该项历史记录吗?");
        builder.setPositiveButton("确定", (dialog, whichButton) ->
                deleteRecordAndReload(record.id, false, true));
        builder.setNegativeButton("取消", null);

        builder.show();
    }

    private void showInputDialog(HistoryRepository.Record record) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setText(record.name);

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("名称");
        builder.setView(input);
        builder.setPositiveButton("确认", (dialog, whichButton) -> {
            String userInput = input.getText().toString();
            renameRecordAndReload(record.id, userInput);
        });
        builder.setNegativeButton("取消", null);

        builder.show();
    }

    private String[] randomOffset(double longitude, double latitude) {
        String max_offset_default = getResources().getString(R.string.setting_random_offset_default);
        double lon_max_offset = Double.parseDouble(Objects.requireNonNull(sharedPreferences.getString("setting_lon_max_offset", max_offset_default)));
        double lat_max_offset = Double.parseDouble(Objects.requireNonNull(sharedPreferences.getString("setting_lat_max_offset", max_offset_default)));

        double randomLonOffset = (Math.random() * 2 - 1) * lon_max_offset;
        double randomLatOffset = (Math.random() * 2 - 1) * lat_max_offset;

        longitude += randomLonOffset / 111320;
        latitude += randomLatOffset / 110574;

        String offsetMessage = String.format(Locale.US, "经度偏移: %.2f米\n纬度偏移: %.2f米", randomLonOffset, randomLatOffset);
        GoUtils.DisplayToast(this, offsetMessage);

        return new String[]{String.valueOf(longitude), String.valueOf(latitude)};
    }

    private void initRecordListView() {
        noRecordText = findViewById(R.id.record_no_textview);
        mSearchLayout = findViewById(R.id.search_linear);
        mRecordListView = findViewById(R.id.record_list_view);
        mAdapter = new RecordAdapter();
        mRecordListView.setAdapter(mAdapter);
        mRecordListView.setOnItemClickListener((adapterView, view, i, l) -> {
            Object raw = adapterView.getItemAtPosition(i);
            if (!(raw instanceof HistoryRepository.Record)) {
                return;
            }
            HistoryRepository.Record record = (HistoryRepository.Record) raw;
            String name = record.name;
            String bd09Longitude = Double.toString(record.bdLng);
            String bd09Latitude = Double.toString(record.bdLat);

            if (sharedPreferences.getBoolean("setting_random_offset", false)) {
                String[] offsetResult = randomOffset(record.bdLng, record.bdLat);
                bd09Longitude = offsetResult[0];
                bd09Latitude = offsetResult[1];
            }

            Intent resultIntent = new Intent();
            resultIntent.putExtra(EXTRA_LOCATION_NAME, name);
            resultIntent.putExtra(EXTRA_BD09_LNG, bd09Longitude);
            resultIntent.putExtra(EXTRA_BD09_LAT, bd09Latitude);
            setResult(RESULT_OK, resultIntent);
            this.finish();
        });

        mRecordListView.setOnItemLongClickListener((parent, view, position, id) -> {
            Object raw = parent.getItemAtPosition(position);
            if (!(raw instanceof HistoryRepository.Record)) {
                return false;
            }
            HistoryRepository.Record record = (HistoryRepository.Record) raw;
            PopupMenu popupMenu = new PopupMenu(HistoryActivity.this, view);
            popupMenu.setGravity(Gravity.END | Gravity.BOTTOM);
            popupMenu.getMenu().add("编辑");
            popupMenu.getMenu().add("删除");

            popupMenu.setOnMenuItemClickListener(item -> {
                switch (item.getTitle().toString()) {
                    case "编辑":
                        showInputDialog(record);
                        return true;
                    case "删除":
                        showDeleteDialog(record);
                        return true;
                    default:
                        return false;
                }
            });

            popupMenu.show();
            return true;
        });
    }

    private String formatCoordinates(double lng, double lat) {
        BigDecimal bdLng = BigDecimal.valueOf(lng).setScale(11, RoundingMode.HALF_UP);
        BigDecimal bdLat = BigDecimal.valueOf(lat).setScale(11, RoundingMode.HALF_UP);
        return "[经度:" + bdLng.doubleValue() + " 纬度:" + bdLat.doubleValue() + "]";
    }

    private void renderRecords(List<HistoryRepository.Record> records) {
        if (mAdapter != null) {
            mAdapter.setRecords(records);
        }
        if (records.isEmpty()) {
            mRecordListView.setVisibility(View.GONE);
            mSearchLayout.setVisibility(View.GONE);
            noRecordText.setVisibility(View.VISIBLE);
        } else {
            noRecordText.setVisibility(View.GONE);
            mRecordListView.setVisibility(View.VISIBLE);
            mSearchLayout.setVisibility(View.VISIBLE);
        }
    }

    private final class RecordAdapter extends BaseAdapter {
        private final List<HistoryRepository.Record> mItems = new ArrayList<>();

        void setRecords(List<HistoryRepository.Record> records) {
            mItems.clear();
            if (records != null) {
                mItems.addAll(records);
            }
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return mItems.size();
        }

        @Override
        public Object getItem(int position) {
            return mItems.get(position);
        }

        @Override
        public long getItemId(int position) {
            return mItems.get(position).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View view = convertView;
            if (view == null) {
                view = LayoutInflater.from(HistoryActivity.this)
                        .inflate(R.layout.history_item, parent, false);
            }
            HistoryRepository.Record record = mItems.get(position);
            TextView idView = view.findViewById(R.id.LocationID);
            TextView locationView = view.findViewById(R.id.LocationText);
            TextView timeView = view.findViewById(R.id.TimeText);
            TextView wgsView = view.findViewById(R.id.WGSLatLngText);
            TextView bdView = view.findViewById(R.id.BDLatLngText);
            idView.setText(Long.toString(record.id));
            locationView.setText(record.name);
            timeView.setText(GoUtils.timeStamp2Date(Long.toString(record.timestampSeconds)));
            wgsView.setText(formatCoordinates(record.wgsLng, record.wgsLat));
            bdView.setText(formatCoordinates(record.bdLng, record.bdLat));
            return view;
        }
    }
}
