package com.yingsuo.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.elvishew.xlog.XLog;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;
import com.yingsuo.route.RouteRecord;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class DataBaseRoute extends SQLiteOpenHelper {
    public static final String TABLE_NAME = "RouteHistory";
    public static final String DB_COLUMN_ID = "DB_COLUMN_ID";
    public static final String DB_COLUMN_NAME = "DB_COLUMN_NAME";
    public static final String DB_COLUMN_POINTS_JSON = "DB_COLUMN_POINTS_JSON";
    public static final String DB_COLUMN_DISTANCE = "DB_COLUMN_DISTANCE";
    public static final String DB_COLUMN_SPEED = "DB_COLUMN_SPEED";
    public static final String DB_COLUMN_LOOP_MODE = "DB_COLUMN_LOOP_MODE";
    public static final String DB_COLUMN_UPDATED_AT = "DB_COLUMN_UPDATED_AT";

    private static final int DB_VERSION = 1;
    private static final String DB_NAME = "RouteHistory.db";
    private static final String CREATE_TABLE = "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " ("
            + DB_COLUMN_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
            + DB_COLUMN_NAME + " TEXT NOT NULL, "
            + DB_COLUMN_POINTS_JSON + " TEXT NOT NULL, "
            + DB_COLUMN_DISTANCE + " REAL NOT NULL, "
            + DB_COLUMN_SPEED + " REAL NOT NULL, "
            + DB_COLUMN_LOOP_MODE + " TEXT NOT NULL, "
            + DB_COLUMN_UPDATED_AT + " BIGINT NOT NULL)";

    public DataBaseRoute(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_TABLE);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 未提供显式迁移路径前禁止破坏性重建，避免升级时静默清空轨迹库
        throw new IllegalStateException(
                "DataBaseRoute 从版本 " + oldVersion + " 升级到 " + newVersion + " 缺少迁移实现，已阻断破坏性升级");
    }

    public static long saveOrUpdateRoute(
            SQLiteDatabase db,
            long existingId,
            String name,
            List<RoutePoint> points,
            double distanceMeters,
            double defaultSpeed,
            RouteLoopMode loopMode
    ) {
        try {
            ContentValues values = new ContentValues();
            values.put(DB_COLUMN_NAME, name);
            values.put(DB_COLUMN_POINTS_JSON, serializePoints(points));
            values.put(DB_COLUMN_DISTANCE, distanceMeters);
            values.put(DB_COLUMN_SPEED, defaultSpeed);
            values.put(DB_COLUMN_LOOP_MODE, (loopMode != null ? loopMode : RouteLoopMode.PING_PONG).name());
            values.put(DB_COLUMN_UPDATED_AT, System.currentTimeMillis() / 1000L);

            if (existingId > 0) {
                int affected = db.update(TABLE_NAME, values, DB_COLUMN_ID + " = ?",
                        new String[]{String.valueOf(existingId)});
                if (affected > 0) {
                    return existingId;
                }
            }
            return db.insert(TABLE_NAME, null, values);
        } catch (Exception e) {
            XLog.e("DATABASE: saveOrUpdateRoute error", e);
            return -1;
        }
    }

    public static List<RouteRecord> getAllRoutes(SQLiteDatabase db) {
        List<RouteRecord> result = new ArrayList<>();
        try (Cursor cursor = db.query(
                TABLE_NAME,
                null,
                null,
                null,
                null,
                null,
                DB_COLUMN_UPDATED_AT + " DESC, " + DB_COLUMN_ID + " DESC"
        )) {
            while (cursor.moveToNext()) {
                long id = cursor.getLong(cursor.getColumnIndexOrThrow(DB_COLUMN_ID));
                String name = cursor.getString(cursor.getColumnIndexOrThrow(DB_COLUMN_NAME));
                String pointsJson = cursor.getString(cursor.getColumnIndexOrThrow(DB_COLUMN_POINTS_JSON));
                double distance = cursor.getDouble(cursor.getColumnIndexOrThrow(DB_COLUMN_DISTANCE));
                double speed = cursor.getDouble(cursor.getColumnIndexOrThrow(DB_COLUMN_SPEED));
                String loopModeStr = cursor.getString(cursor.getColumnIndexOrThrow(DB_COLUMN_LOOP_MODE));
                long updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(DB_COLUMN_UPDATED_AT));
                List<RoutePoint> points = deserializePoints(pointsJson);
                if (points.size() >= 2) {
                    result.add(new RouteRecord(
                            id,
                            name,
                            points,
                            distance,
                            speed,
                            RouteLoopMode.fromName(loopModeStr),
                            updatedAt
                    ));
                }
            }
        } catch (Exception e) {
            XLog.e("DATABASE: getAllRoutes error", e);
        }
        return result;
    }

    public static boolean renameRoute(SQLiteDatabase db, long id, String newName) {
        try {
            ContentValues values = new ContentValues();
            values.put(DB_COLUMN_NAME, newName);
            values.put(DB_COLUMN_UPDATED_AT, System.currentTimeMillis() / 1000L);
            return db.update(TABLE_NAME, values, DB_COLUMN_ID + " = ?",
                    new String[]{String.valueOf(id)}) > 0;
        } catch (Exception e) {
            XLog.e("DATABASE: renameRoute error", e);
            return false;
        }
    }

    public static boolean deleteRoute(SQLiteDatabase db, long id) {
        try {
            return db.delete(TABLE_NAME, DB_COLUMN_ID + " = ?",
                    new String[]{String.valueOf(id)}) > 0;
        } catch (Exception e) {
            XLog.e("DATABASE: deleteRoute error", e);
            return false;
        }
    }

    private static String serializePoints(List<RoutePoint> points) throws JSONException {
        JSONArray array = new JSONArray();
        for (RoutePoint point : points) {
            JSONObject obj = new JSONObject();
            obj.put("bdLng", point.getBdLng());
            obj.put("bdLat", point.getBdLat());
            obj.put("wgsLng", point.getWgsLng());
            obj.put("wgsLat", point.getWgsLat());
            array.put(obj);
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
                points.add(RoutePoint.fromRaw(
                        bdLng,
                        bdLat,
                        obj.getDouble("wgsLng"),
                        obj.getDouble("wgsLat")
                ));
            } else {
                points.add(RoutePoint.fromBd09(bdLng, bdLat));
            }
        }
        return points;
    }
}
