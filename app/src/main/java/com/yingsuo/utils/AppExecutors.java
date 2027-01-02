package com.yingsuo.utils;

import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 应用级数据库 IO 与主线程切换工具：Room 读写放到单线程队列保证操作顺序，结果再切回主线程更新界面。
 */
public final class AppExecutors {
    private static final ExecutorService DB_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "gogogo-db");
        thread.setDaemon(true);
        return thread;
    });
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private AppExecutors() {
    }

    public static void io(Runnable task) {
        if (task != null) {
            DB_EXECUTOR.execute(task);
        }
    }

    public static void main(Runnable task) {
        if (task == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            MAIN_HANDLER.post(task);
        }
    }
}
