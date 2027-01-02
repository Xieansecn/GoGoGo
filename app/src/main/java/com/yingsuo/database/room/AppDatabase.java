package com.yingsuo.database.room;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(entities = {
        HistoryLocationEntity.class,
        SearchHistoryEntity.class,
        RouteLibraryEntity.class,
        MigrationStateEntity.class
}, version = 1, exportSchema = true)
public abstract class AppDatabase extends RoomDatabase {
    public static final String DB_NAME = "gogogo.db";

    public abstract HistoryLocationDao historyLocationDao();

    public abstract SearchHistoryDao searchHistoryDao();

    public abstract RouteLibraryDao routeLibraryDao();

    public abstract MigrationStateDao migrationStateDao();
}
