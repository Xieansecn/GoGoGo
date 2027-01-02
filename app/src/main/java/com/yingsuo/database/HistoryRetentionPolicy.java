package com.yingsuo.database;

/**
 * 历史记录有效期策略：只有有限且落在允许范围内的天数才生效，其余一律回退默认值，
 * 避免 NaN、负数或超大值把清理阈值推到未来而误删全部历史。
 */
public final class HistoryRetentionPolicy {
    public static final double DEFAULT_DAYS = 7.0;
    public static final double MIN_DAYS = 1.0;
    public static final double MAX_DAYS = 3650.0;
    private static final long SECONDS_PER_DAY = 24L * 60L * 60L;

    private HistoryRetentionPolicy() {
    }

    public static boolean isValidDays(double days) {
        return Double.isFinite(days) && days >= MIN_DAYS && days <= MAX_DAYS;
    }

    public static double normalizeDays(double days) {
        return isValidDays(days) ? days : DEFAULT_DAYS;
    }

    /**
     * 计算历史记录的清理截止时间（秒）：早于该时间戳的记录应被清理。
     */
    public static long cutoffTimestampSeconds(long nowMillis, double days) {
        double normalized = normalizeDays(days);
        long retentionSeconds = (long) (normalized * SECONDS_PER_DAY);
        return nowMillis / 1000L - retentionSeconds;
    }
}
