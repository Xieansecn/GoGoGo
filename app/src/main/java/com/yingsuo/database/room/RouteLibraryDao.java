package com.yingsuo.database.room;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import java.util.List;

@Dao
public interface RouteLibraryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(RouteLibraryEntity entity);

    @Update
    int update(RouteLibraryEntity entity);

    @Query("SELECT * FROM route_library ORDER BY updatedAtSec DESC, id DESC")
    List<RouteLibraryEntity> getAll();

    @Query("SELECT * FROM route_library WHERE id = :id LIMIT 1")
    RouteLibraryEntity findById(long id);

    @Query("UPDATE route_library SET name = :newName, updatedAtSec = :updatedAt WHERE id = :id")
    int rename(long id, String newName, long updatedAt);

    @Query("DELETE FROM route_library WHERE id = :id")
    int deleteById(long id);
}
