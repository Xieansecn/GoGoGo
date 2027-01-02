package com.yingsuo.database;

import android.content.Context;

import com.elvishew.xlog.XLog;
import com.yingsuo.database.room.AppDatabase;
import com.yingsuo.database.room.AppDatabaseProvider;
import com.yingsuo.database.room.RouteLibraryEntity;
import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteRecord;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** 轨迹库 Room 仓储：将页面的轨迹保存/查询/重命名/删除切换到 gogogo.db；调用方需在后台线程执行。 */
public class RouteLibraryRepository {
    private final Context mAppContext;

    public RouteLibraryRepository(Context context) {
        mAppContext = context.getApplicationContext();
    }

    private AppDatabase db() {
        return AppDatabaseProvider.get(mAppContext);
    }

    public long saveOrUpdateRoute(long existingId, String name, List<RoutePoint> points,
                                  double distanceMeters, double defaultSpeed, RouteLoopMode loopMode) {
        if (points == null || points.size() < 2) {
            return -1;
        }
        try {
            final AppDatabase database = db();
            long now = System.currentTimeMillis() / 1000L;
            RouteLibraryEntity entity = new RouteLibraryEntity();
            entity.pointsJson = serializePoints(points);
            entity.pointCount = points.size();
            entity.name = name;
            entity.totalDistanceM = distanceMeters;
            entity.defaultSpeedM = RouteEngine.normalizeSpeedMps(defaultSpeed);
            entity.loopMode = (loopMode != null ? loopMode : RouteLoopMode.PING_PONG).name();
            entity.updatedAtSec = now;
            entity.createdAtSec = now;
            if (existingId > 0) {
                RouteLibraryEntity existing = database.routeLibraryDao().findById(existingId);
                if (existing != null) {
                    entity.id = existingId;
                    entity.createdAtSec = existing.createdAtSec > 0 ? existing.createdAtSec : now;
                    if (database.routeLibraryDao().update(entity) > 0) {
                        return existingId;
                    }
                }
            }
            entity.id = 0;
            return database.routeLibraryDao().insert(entity);
        } catch (Exception e) {
            XLog.e("RouteLibraryRepository: saveOrUpdateRoute failed", e);
            return -1;
        }
    }

    public List<RouteRecord> getAllRoutes() {
        List<RouteRecord> result = new ArrayList<>();
        try {
            for (RouteLibraryEntity entity : db().routeLibraryDao().getAll()) {
                try {
                    List<RoutePoint> points = deserializePoints(entity.pointsJson);
                    if (points.size() >= 2) {
                        result.add(new RouteRecord(entity.id, entity.name, points,
                                entity.totalDistanceM, entity.defaultSpeedM,
                                RouteLoopMode.fromName(entity.loopMode), entity.updatedAtSec));
                    }
                } catch (Exception badRow) {
                    XLog.w("RouteLibraryRepository: 跳过损坏轨迹 id=" + entity.id);
                }
            }
        } catch (RuntimeException e) {
            XLog.e("RouteLibraryRepository: getAllRoutes failed", e);
        }
        return result;
    }

    public boolean renameRoute(long id, String newName) {
        try {
            if (newName == null || newName.trim().isEmpty()) {
                return false;
            }
            return db().routeLibraryDao().rename(id, newName, System.currentTimeMillis() / 1000L) > 0;
        } catch (RuntimeException e) {
            XLog.e("RouteLibraryRepository: renameRoute failed", e);
            return false;
        }
    }

    public boolean deleteRoute(long id) {
        try {
            return db().routeLibraryDao().deleteById(id) > 0;
        } catch (RuntimeException e) {
            XLog.e("RouteLibraryRepository: deleteRoute failed", e);
            return false;
        }
    }

    private static String serializePoints(List<RoutePoint> points) throws JSONException {
        JSONArray array = new JSONArray();
        if (points != null) {
            for (RoutePoint point : points) {
                JSONObject obj = new JSONObject();
                obj.put("bdLng", point.getBdLng());
                obj.put("bdLat", point.getBdLat());
                obj.put("wgsLng", point.getWgsLng());
                obj.put("wgsLat", point.getWgsLat());
                array.put(obj);
            }
        }
        return array.toString();
    }

    private static List<RoutePoint> deserializePoints(String json) throws JSONException {
        List<RoutePoint> points = new ArrayList<>();
        JSONArray array = new JSONArray(json);
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.getJSONObject(i);
            double bdLng = obj.getDouble("bdLng");
            double bdLat = obj.getDouble("bdLat");
            if (obj.has("wgsLng") && obj.has("wgsLat")) {
                points.add(RoutePoint.fromRaw(bdLng, bdLat, obj.getDouble("wgsLng"), obj.getDouble("wgsLat")));
            } else {
                points.add(RoutePoint.fromBd09(bdLng, bdLat));
            }
        }
        return points;
    }
}
