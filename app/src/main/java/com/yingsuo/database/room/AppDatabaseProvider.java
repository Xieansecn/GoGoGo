package com.yingsuo.database.room;

import android.content.Context;

import androidx.room.Room;

import com.elvishew.xlog.XLog;

/** 单库 gogogo.db 的唯一打开入口；严禁配置 fallbackToDestructiveMigration。 */
public final class AppDatabaseProvider {
    private static volatile AppDatabase sInstance;
    private static volatile boolean sMigrationChecked = false;

    private AppDatabaseProvider() {
    }

    /**
     * 仅供数据库实现类内部调用：只返回未触发旧库迁移的 Room 实例，避免迁移流程递归获取入口。
     */
    static AppDatabase getRaw(Context context) {
        if (sInstance == null) {
            synchronized (AppDatabaseProvider.class) {
                if (sInstance == null) {
                    sInstance = Room.databaseBuilder(
                            context.getApplicationContext(), AppDatabase.class, AppDatabase.DB_NAME)
                            .build();
                }
            }
        }
        return sInstance;
    }

    /**
     * 返回 Room 实例；首次访问时在当前线程完成旧三库 -> gogogo.db 的幂等事务迁移。
     * 调用方必须在后台线程执行，禁止在界面主线程直接访问。
     */
    public static AppDatabase get(Context context) {
        AppDatabase db = getRaw(context);
        if (!sMigrationChecked) {
            synchronized (AppDatabaseProvider.class) {
                if (!sMigrationChecked) {
                    try {
                        LegacyDataMigrator.migrateIfNeeded(context.getApplicationContext(), db);
                        sMigrationChecked = true;
                    } catch (RuntimeException e) {
                        // 迁移事务失败会整体回滚且旧库保持不变，下次访问时重试
                        XLog.e("AppDatabaseProvider: legacy migration failed", e);
                    }
                }
            }
        }
        return db;
    }
}
