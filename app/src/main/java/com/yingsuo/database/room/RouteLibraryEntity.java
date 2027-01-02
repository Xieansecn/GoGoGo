package com.yingsuo.database.room;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "route_library", indices = {@Index(value = {"updatedAtSec", "id"})})
public class RouteLibraryEntity {
    @PrimaryKey(autoGenerate = true)
    public long id;
    @ColumnInfo(name = "name") public String name;
    @ColumnInfo(name = "pointsJson") public String pointsJson;
    @ColumnInfo(name = "pointCount") public int pointCount;
    @ColumnInfo(name = "totalDistanceM") public double totalDistanceM;
    @ColumnInfo(name = "defaultSpeedM") public double defaultSpeedM;
    @ColumnInfo(name = "loopMode") public String loopMode;
    @ColumnInfo(name = "createdAtSec") public long createdAtSec;
    @ColumnInfo(name = "updatedAtSec") public long updatedAtSec;
}
