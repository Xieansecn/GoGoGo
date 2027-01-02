package com.yingsuo.database.room;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "search_history")
public class SearchHistoryEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @ColumnInfo(name = "keyword") public String keyword;
    @ColumnInfo(name = "name") public String name;
    @ColumnInfo(name = "bdLng") public double bdLng;
    @ColumnInfo(name = "bdLat") public double bdLat;
    @ColumnInfo(name = "createdAtSec") public long createdAtSec;
    @ColumnInfo(name = "description") public String description;
    @ColumnInfo(name = "isLocation") public int isLocation;
    @ColumnInfo(name = "customLng") public String customLng;
    @ColumnInfo(name = "customLat") public String customLat;
}
