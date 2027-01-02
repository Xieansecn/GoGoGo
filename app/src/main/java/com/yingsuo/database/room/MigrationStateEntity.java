package com.yingsuo.database.room;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "migration_state")
public class MigrationStateEntity {
    @PrimaryKey @NonNull
    @ColumnInfo(name = "migrationKey")
    public String migrationKey;
    @ColumnInfo(name = "importedLocationCount") public int importedLocationCount;
    @ColumnInfo(name = "importedSearchCount") public int importedSearchCount;
    @ColumnInfo(name = "importedRouteCount") public int importedRouteCount;
    @ColumnInfo(name = "skippedRouteCount") public int skippedRouteCount;
    @ColumnInfo(name = "completedAtMs") public long completedAtMs;
}
