package com.yingsuo.database.room;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface HistoryLocationDao {
    @Insert
    long insert(HistoryLocationEntity entity);

    @Query("SELECT * FROM history_location ORDER BY createdAtSec DESC, id DESC")
    List<HistoryLocationEntity> getAll();

    @Query("DELETE FROM history_location WHERE createdAtSec < :cutoffSeconds")
    int deleteOlderThan(long cutoffSeconds);

    @Query("DELETE FROM history_location WHERE id = :id")
    int deleteById(long id);

    @Query("DELETE FROM history_location WHERE wgsLng = :lng AND wgsLat = :lat")
    int deleteByCoords(double lng, double lat);

    @Query("UPDATE history_location SET name = :name WHERE id = :id")
    int updateName(long id, String name);

    @Query("DELETE FROM history_location")
    int clear();
}
