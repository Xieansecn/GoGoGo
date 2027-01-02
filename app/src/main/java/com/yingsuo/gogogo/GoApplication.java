package com.yingsuo.gogogo;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.preference.PreferenceManager;

import com.elvishew.xlog.LogConfiguration;
import com.elvishew.xlog.LogLevel;
import com.elvishew.xlog.XLog;
import com.elvishew.xlog.printer.ConsolePrinter;
import com.elvishew.xlog.printer.Printer;
import com.elvishew.xlog.printer.file.FilePrinter;
import com.elvishew.xlog.printer.file.backup.FileSizeBackupStrategy2;
import com.elvishew.xlog.printer.file.clean.FileLastModifiedCleanStrategy;
import com.elvishew.xlog.printer.file.naming.ChangelessFileNameGenerator;

import java.io.File;

public class GoApplication extends Application {
    public static final String APP_NAME = "GoGoGo";
    public static final String LOG_FILE_NAME = APP_NAME + ".log";
    public static final String KEY_SETTING_LOG_OFF = "setting_log_off";
    private static final long MAX_LOG_FILE_SIZE = 2L * 1024 * 1024;
    private static final int MAX_LOG_BACKUP_COUNT = 3;
    private static final long MAX_TIME = 1000L * 60 * 60 * 24 * 3;

    @Override
    public void onCreate() {
        super.onCreate();
        // 只初始化不采集位置的日志组件；百度地图/定位 SDK 必须等用户在欢迎页同意后由 BaiduSdkInitializer 初始化
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);
        applyLogConfig(this, prefs.getBoolean(KEY_SETTING_LOG_OFF, false));
    }

    /**
     * 按“关闭日志”开关重新配置 XLog：关闭时不创建文件打印器且级别为 NONE。
     */
    public static void applyLogConfig(Context context, boolean logOff) {
        Context app = context.getApplicationContext();
        if (logOff) {
            LogConfiguration disabled = new LogConfiguration.Builder()
                    .logLevel(LogLevel.NONE)
                    .tag(APP_NAME)
                    .build();
            XLog.init(disabled);
            return;
        }
        LogConfiguration.Builder builder = new LogConfiguration.Builder()
                .logLevel(BuildConfig.DEBUG ? LogLevel.ALL : LogLevel.INFO)
                .tag(APP_NAME)
                .enableThreadInfo();
        if (BuildConfig.DEBUG) {
            builder.enableStackTrace(2).enableBorder();
        }
        LogConfiguration config = builder.build();

        Printer consolePrinter = new ConsolePrinter();
        File logPath = app.getExternalFilesDir("Logs");
        if (logPath == null) {
            XLog.init(config, consolePrinter);
            return;
        }
        Printer filePrinter = new FilePrinter
                .Builder(logPath.getPath())
                .fileNameGenerator(new ChangelessFileNameGenerator(LOG_FILE_NAME))
                .backupStrategy(new FileSizeBackupStrategy2(MAX_LOG_FILE_SIZE, MAX_LOG_BACKUP_COUNT))
                .cleanStrategy(new FileLastModifiedCleanStrategy(MAX_TIME))
                .build();
        XLog.init(config, consolePrinter, filePrinter);
    }
}