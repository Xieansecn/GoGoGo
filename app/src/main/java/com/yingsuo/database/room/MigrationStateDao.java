package com.yingsuo.database.room;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface MigrationStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(MigrationStateEntity state);

    @Query("SELECT * FROM migration_state WHERE migrationKey = :key LIMIT 1")
    MigrationStateEntity find(String key);
}
