package com.yingsuo.database.room;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "history_location", indices = {@Index(value = "createdAtSec")})
public class HistoryLocationEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @ColumnInfo(name = "name")
    public String name;
    @ColumnInfo(name = "wgsLng") @NonNull
    public double wgsLng;
    @ColumnInfo(name = "wgsLat") @NonNull
    public double wgsLat;
    @ColumnInfo(name = "bdLng") @NonNull
    public double bdLng;
    @ColumnInfo(name = "bdLat") @NonNull
    public double bdLat;
    @ColumnInfo(name = "createdAtSec")
    public long createdAtSec;
}
