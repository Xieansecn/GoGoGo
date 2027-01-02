package com.yingsuo.database;

import android.content.Context;

import com.elvishew.xlog.XLog;
import com.yingsuo.database.room.AppDatabase;
import com.yingsuo.database.room.AppDatabaseProvider;
import com.yingsuo.database.room.HistoryLocationEntity;
import com.yingsuo.utils.GeoPoint;

import java.util.ArrayList;
import java.util.List;

/** 历史位置 Room 仓储：返回实体对象，读写均走 gogogo.db；调用方需在后台线程执行。 */
public class HistoryRepository {
    public static final class Record {
        public final int id;
        public final String name;
        public final double wgsLng;
        public final double wgsLat;
        public final long timestampSeconds;
        public final double bdLng;
        public final double bdLat;

        Record(int id, String name, double wgsLng, double wgsLat, long timestampSeconds,
               double bdLng, double bdLat) {
            this.id = id;
            this.name = name;
            this.wgsLng = wgsLng;
            this.wgsLat = wgsLat;
            this.timestampSeconds = timestampSeconds;
            this.bdLng = bdLng;
            this.bdLat = bdLat;
        }
    }

    private final Context mAppContext;

    public HistoryRepository(Context context) {
        mAppContext = context.getApplicationContext();
    }

    private AppDatabase db() {
        return AppDatabaseProvider.get(mAppContext);
    }

    public List<Record> getAllRecords() {
        List<Record> result = new ArrayList<>();
        for (HistoryLocationEntity entity : db().historyLocationDao().getAll()) {
            result.add(new Record((int) entity.id, entity.name, entity.wgsLng, entity.wgsLat,
                    entity.createdAtSec, entity.bdLng, entity.bdLat));
        }
        return result;
    }

    /**
     * 原子替换同坐标历史：删除旧记录与插入新记录在同一事务内提交。
     */
    public boolean saveLocation(double wgsLng, double wgsLat, double bdLng, double bdLat,
                                String name, long createdAtSec) {
        if (!GeoPoint.isValidLongitude(wgsLng) || !GeoPoint.isValidLatitude(wgsLat)
                || !GeoPoint.isValidLongitude(bdLng) || !GeoPoint.isValidLatitude(bdLat)) {
            XLog.w("HistoryRepository: 忽略非法坐标");
            return false;
        }
        final long timestamp = createdAtSec > 0L
                ? createdAtSec
                : System.currentTimeMillis() / 1000L;
        try {
            final AppDatabase database = db();
            database.runInTransaction(() -> {
                database.historyLocationDao().deleteByCoords(wgsLng, wgsLat);
                HistoryLocationEntity entity = new HistoryLocationEntity();
                entity.name = name;
                entity.wgsLng = wgsLng;
                entity.wgsLat = wgsLat;
                entity.bdLng = bdLng;
                entity.bdLat = bdLat;
                entity.createdAtSec = timestamp;
                if (database.historyLocationDao().insert(entity) <= 0L) {
                    throw new IllegalStateException("insert history location failed");
                }
            });
            return true;
        } catch (RuntimeException e) {
            XLog.e("HistoryRepository: saveLocation failed", e);
            return false;
        }
    }

    public void deleteOlderThan(long cutoffSeconds) {
        db().historyLocationDao().deleteOlderThan(cutoffSeconds);
    }

    public void deleteById(long id) {
        db().historyLocationDao().deleteById(id);
    }

    public void deleteAll() {
        db().historyLocationDao().clear();
    }

    public void updateName(long id, String name) {
        db().historyLocationDao().updateName(id, name);
    }
}
