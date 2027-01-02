package com.yingsuo.database.room;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 旧三库 -> gogogo.db 的幂等事务迁移：导入数据与 migration_state 在同一事务内提交；
 * 损坏轨迹计入 skippedRouteCount 而不截断其余记录；提交成功后旧库改名为 .legacy.bak。
 */
public final class LegacyDataMigrator {
    public static final String MIGRATION_KEY = "legacy_sqlite_import_v1";
    private static final String NOTICE_PREFS = "legacy_migration_notice";
    private static final String NOTICE_KEY_SKIPPED_ROUTES = "skipped_routes";

    public static final class Result {
        public final int importedLocationCount;
        public final int importedSearchCount;
        public final int importedRouteCount;
        public final int skippedRouteCount;

        Result(int loc, int search, int route, int skipped) {
            importedLocationCount = loc;
            importedSearchCount = search;
            importedRouteCount = route;
            skippedRouteCount = skipped;
        }
    }

    private LegacyDataMigrator() {
    }

    public static boolean isCompleted(AppDatabase db) {
        return db.migrationStateDao().find(MIGRATION_KEY) != null;
    }

    /**
     * 使用已打开的 AppDatabase 执行迁移，供 AppDatabaseProvider 在首次获取数据库时串行调用。
     */
    public static Result migrateIfNeeded(Context context, AppDatabase db) {
        if (isCompleted(db)) {
            return null;
        }
        File legacyDir = context.getDatabasePath("HistoryLocation.db").getParentFile();
        File locFile = new File(legacyDir, "HistoryLocation.db");
        File searchFile = new File(legacyDir, "HistorySearch.db");
        File routeFile = new File(legacyDir, "RouteHistory.db");

        List<HistoryLocationEntity> locations = readLocations(locFile);
        List<SearchHistoryEntity> searches = readSearches(searchFile);
        int[] counters = new int[]{0};
        final List<RouteLibraryEntity> routes = readRoutesWithSkipped(routeFile, counters);
        final int skippedRoutes = counters[0];

        final Result result = new Result(locations.size(), searches.size(), routes.size(), skippedRoutes);
        db.runInTransaction(() -> {
            for (HistoryLocationEntity entity : locations) {
                db.historyLocationDao().insert(entity);
            }
            for (SearchHistoryEntity entity : searches) {
                db.searchHistoryDao().insert(entity);
            }
            for (RouteLibraryEntity entity : routes) {
                db.routeLibraryDao().insert(entity);
            }
            MigrationStateEntity state = new MigrationStateEntity();
            state.migrationKey = MIGRATION_KEY;
            state.importedLocationCount = result.importedLocationCount;
            state.importedSearchCount = result.importedSearchCount;
            state.importedRouteCount = result.importedRouteCount;
            state.skippedRouteCount = result.skippedRouteCount;
            state.completedAtMs = System.currentTimeMillis();
            db.migrationStateDao().upsert(state);
        });

        if (result.skippedRouteCount > 0) {
            context.getApplicationContext()
                    .getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(NOTICE_KEY_SKIPPED_ROUTES, result.skippedRouteCount)
                    .apply();
        }
        renameToBackup(locFile);
        renameToBackup(searchFile);
        renameToBackup(routeFile);
        return result;
    }

    /**
     * 读取并清除一次性的“旧轨迹损坏未导入”提示计数；无提示时返回 0。
     */
    public static int consumeSkippedRoutesNotice(Context context) {
        SharedPreferences prefs = context.getApplicationContext()
                .getSharedPreferences(NOTICE_PREFS, Context.MODE_PRIVATE);
        int count = prefs.getInt(NOTICE_KEY_SKIPPED_ROUTES, 0);
        if (count > 0) {
            prefs.edit().remove(NOTICE_KEY_SKIPPED_ROUTES).apply();
        }
        return count;
    }

    private static void renameToBackup(File file) {
        if (file != null && file.exists()) {
            File backup = new File(file.getParentFile(), file.getName() + ".legacy.bak");
            if (!backup.exists()) {
                //noinspection ResultOfMethodCallIgnored
                file.renameTo(backup);
            }
        }
    }

    private static SQLiteDatabase openReadOnly(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        try {
            return SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
        } catch (Exception e) {
            return null;
        }
    }

    private static List<HistoryLocationEntity> readLocations(File file) {
        List<HistoryLocationEntity> result = new ArrayList<>();
        SQLiteDatabase db = openReadOnly(file);
        if (db == null) {
            return result;
        }
        try (Cursor c = db.query("HistoryLocation", null, "DB_COLUMN_ID > ?", new String[]{"0"},
                null, null, null)) {
            while (c.moveToNext()) {
                try {
                    HistoryLocationEntity e = new HistoryLocationEntity();
                    e.id = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_ID"));
                    e.name = c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LOCATION"));
                    e.wgsLng = Double.parseDouble(c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LONGITUDE_WGS84")));
                    e.wgsLat = Double.parseDouble(c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LATITUDE_WGS84")));
                    e.createdAtSec = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_TIMESTAMP"));
                    e.bdLng = Double.parseDouble(c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LONGITUDE_CUSTOM")));
                    e.bdLat = Double.parseDouble(c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LATITUDE_CUSTOM")));
                    result.add(e);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        } finally {
            db.close();
        }
        return result;
    }

    private static List<SearchHistoryEntity> readSearches(File file) {
        List<SearchHistoryEntity> result = new ArrayList<>();
        SQLiteDatabase db = openReadOnly(file);
        if (db == null) {
            return result;
        }
        try (Cursor c = db.query("HistorySearch", null, "DB_COLUMN_ID > ?", new String[]{"0"},
                null, null, null)) {
            while (c.moveToNext()) {
                try {
                    SearchHistoryEntity e = new SearchHistoryEntity();
                    e.id = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_ID"));
                    e.keyword = c.getString(c.getColumnIndexOrThrow("DB_COLUMN_KEY"));
                    e.description = getStringOrNull(c, "DB_COLUMN_DESCRIPTION");
                    e.name = e.description;
                    e.createdAtSec = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_TIMESTAMP"));
                    e.isLocation = getIntOrDefault(c, "DB_COLUMN_IS_LOCATION", 0);
                    e.customLng = getStringOrNull(c, "DB_COLUMN_LONGITUDE_CUSTOM");
                    e.customLat = getStringOrNull(c, "DB_COLUMN_LATITUDE_CUSTOM");
                    e.bdLng = parseDoubleOrZero(e.customLng);
                    e.bdLat = parseDoubleOrZero(e.customLat);
                    result.add(e);
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        } finally {
            db.close();
        }
        return result;
    }

    private static String getStringOrNull(Cursor c, String column) {
        int index = c.getColumnIndex(column);
        return index >= 0 && !c.isNull(index) ? c.getString(index) : null;
    }

    private static int getIntOrDefault(Cursor c, String column, int fallback) {
        int index = c.getColumnIndex(column);
        return index >= 0 && !c.isNull(index) ? c.getInt(index) : fallback;
    }

    private static double parseDoubleOrZero(String raw) {
        try {
            return raw != null ? Double.parseDouble(raw) : 0.0;
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private static List<RouteLibraryEntity> readRoutesWithSkipped(File file, int[] skipped) {
        List<RouteLibraryEntity> result = new ArrayList<>();
        SQLiteDatabase db = openReadOnly(file);
        if (db == null) {
            return result;
        }
        try (Cursor c = db.query("RouteHistory", null, null, null, null, null, null)) {
            while (c.moveToNext()) {
                try {
                    String pointsJson = c.getString(c.getColumnIndexOrThrow("DB_COLUMN_POINTS_JSON"));
                    JSONArray pointsArray = new JSONArray(pointsJson);
                    if (pointsArray.length() < 2) {
                        throw new JSONException("route requires at least 2 points");
                    }
                    RouteLibraryEntity e = new RouteLibraryEntity();
                    e.id = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_ID"));
                    e.name = c.getString(c.getColumnIndexOrThrow("DB_COLUMN_NAME"));
                    e.pointsJson = pointsJson;
                    e.pointCount = pointsArray.length();
                    e.totalDistanceM = c.getDouble(c.getColumnIndexOrThrow("DB_COLUMN_DISTANCE"));
                    e.defaultSpeedM = c.getDouble(c.getColumnIndexOrThrow("DB_COLUMN_SPEED"));
                    String loopMode = c.getString(c.getColumnIndexOrThrow("DB_COLUMN_LOOP_MODE"));
                    e.loopMode = loopMode != null ? loopMode : "PING_PONG";
                    e.updatedAtSec = c.getLong(c.getColumnIndexOrThrow("DB_COLUMN_UPDATED_AT"));
                    e.createdAtSec = e.updatedAtSec;
                    result.add(e);
                } catch (Exception badRow) {
                    skipped[0]++;
                }
            }
        } catch (Exception ignored) {
        } finally {
            db.close();
        }
        return result;
    }
}
