package com.yingsuo.database;

import android.content.Context;

import com.elvishew.xlog.XLog;
import com.yingsuo.database.room.AppDatabase;
import com.yingsuo.database.room.AppDatabaseProvider;
import com.yingsuo.database.room.SearchHistoryEntity;
import com.yingsuo.utils.GeoPoint;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 搜索历史 Room 仓储：保存/查询/删除均走 gogogo.db；调用方需在后台线程执行。 */
public class SearchHistoryRepository {
    public static final String KEYWORD_DESCRIPTION = "搜索关键字";

    private final Context mAppContext;

    public SearchHistoryRepository(Context context) {
        mAppContext = context.getApplicationContext();
    }

    private AppDatabase db() {
        return AppDatabaseProvider.get(mAppContext);
    }

    /** 保存搜索关键词：同关键词记录在同一事务内先删后插，避免重复堆积。 */
    public boolean saveKeyword(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) {
            return false;
        }
        return replaceEntry(keyword, KEYWORD_DESCRIPTION, DataBaseHistorySearch.DB_SEARCH_TYPE_KEY,
                null, null, 0.0, 0.0);
    }

    /** 保存带坐标的搜索结果：同关键词记录在同一事务内先删后插。 */
    public boolean saveLocationResult(String key, String description, double bdLng, double bdLat,
                                      double wgsLng, double wgsLat) {
        if (key == null || key.trim().isEmpty()
                || !GeoPoint.isValidLongitude(bdLng) || !GeoPoint.isValidLatitude(bdLat)
                || !GeoPoint.isValidLongitude(wgsLng) || !GeoPoint.isValidLatitude(wgsLat)) {
            return false;
        }
        return replaceEntry(key, description, DataBaseHistorySearch.DB_SEARCH_TYPE_RESULT,
                Double.toString(bdLng), Double.toString(bdLat), bdLng, bdLat);
    }

    private boolean replaceEntry(String keyword, String description, int isLocation,
                                 String customLng, String customLat, double bdLng, double bdLat) {
        final long now = System.currentTimeMillis() / 1000L;
        try {
            final AppDatabase database = db();
            database.runInTransaction(() -> {
                database.searchHistoryDao().deleteByKeyword(keyword);
                SearchHistoryEntity entity = new SearchHistoryEntity();
                entity.keyword = keyword;
                entity.description = description;
                entity.name = description;
                entity.isLocation = isLocation;
                entity.customLng = customLng;
                entity.customLat = customLat;
                entity.bdLng = bdLng;
                entity.bdLat = bdLat;
                entity.createdAtSec = now;
                if (database.searchHistoryDao().insert(entity) <= 0L) {
                    throw new IllegalStateException("insert search history failed");
                }
            });
            return true;
        } catch (RuntimeException e) {
            XLog.e("SearchHistoryRepository: replaceEntry failed", e);
            return false;
        }
    }

    public void deleteByKeyword(String keyword) {
        if (keyword != null) {
            db().searchHistoryDao().deleteByKeyword(keyword);
        }
    }

    public List<Map<String, Object>> getAllAsDisplayMaps() {
        List<Map<String, Object>> data = new ArrayList<>();
        for (SearchHistoryEntity e : db().searchHistoryDao().getAll()) {
            Map<String, Object> item = new HashMap<>();
            item.put(DataBaseHistorySearch.DB_COLUMN_KEY, e.keyword);
            item.put(DataBaseHistorySearch.DB_COLUMN_DESCRIPTION, e.description);
            item.put(DataBaseHistorySearch.DB_COLUMN_TIMESTAMP, String.valueOf(e.createdAtSec));
            item.put(DataBaseHistorySearch.DB_COLUMN_IS_LOCATION, String.valueOf(e.isLocation));
            item.put(DataBaseHistorySearch.DB_COLUMN_LONGITUDE_CUSTOM, e.customLng);
            item.put(DataBaseHistorySearch.DB_COLUMN_LATITUDE_CUSTOM, e.customLat);
            data.add(item);
        }
        return data;
    }
}
