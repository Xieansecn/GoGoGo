package com.yingsuo.database.room;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface SearchHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(SearchHistoryEntity entity);

    @Query("SELECT * FROM search_history ORDER BY createdAtSec DESC, id DESC")
    List<SearchHistoryEntity> getAll();

    @Query("DELETE FROM search_history WHERE keyword = :keyword")
    int deleteByKeyword(String keyword);
}
