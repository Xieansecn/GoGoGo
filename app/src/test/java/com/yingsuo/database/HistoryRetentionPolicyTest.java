package com.yingsuo.database;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HistoryRetentionPolicyTest {

    @Test
    public void acceptsOnlyFiniteDaysWithinRange() {
        assertTrue(HistoryRetentionPolicy.isValidDays(1));
        assertTrue(HistoryRetentionPolicy.isValidDays(7));
        assertTrue(HistoryRetentionPolicy.isValidDays(3650));

        assertFalse(HistoryRetentionPolicy.isValidDays(0));
        assertFalse(HistoryRetentionPolicy.isValidDays(0.0000001));
        assertFalse(HistoryRetentionPolicy.isValidDays(-1));
        assertFalse(HistoryRetentionPolicy.isValidDays(3650.1));
        assertFalse(HistoryRetentionPolicy.isValidDays(Double.NaN));
        assertFalse(HistoryRetentionPolicy.isValidDays(Double.POSITIVE_INFINITY));
        assertFalse(HistoryRetentionPolicy.isValidDays(Double.NEGATIVE_INFINITY));
        assertFalse(HistoryRetentionPolicy.isValidDays(1e30));
    }

    @Test
    public void invalidDaysFallBackToDefault() {
        assertEquals(HistoryRetentionPolicy.DEFAULT_DAYS, HistoryRetentionPolicy.normalizeDays(0), 0);
        assertEquals(HistoryRetentionPolicy.DEFAULT_DAYS, HistoryRetentionPolicy.normalizeDays(-1), 0);
        assertEquals(HistoryRetentionPolicy.DEFAULT_DAYS, HistoryRetentionPolicy.normalizeDays(Double.NaN), 0);
        assertEquals(HistoryRetentionPolicy.DEFAULT_DAYS, HistoryRetentionPolicy.normalizeDays(Double.POSITIVE_INFINITY), 0);
        assertEquals(7, HistoryRetentionPolicy.normalizeDays(7), 0);
    }

    @Test
    public void cutoffIsNeverInTheFutureForInvalidInput() {
        long nowMillis = 1_800_000_000_000L;
        long nowSeconds = nowMillis / 1000L;

        assertEquals(nowSeconds - 7L * 86400L,
                HistoryRetentionPolicy.cutoffTimestampSeconds(nowMillis, 7));

        for (double bad : new double[]{0, -1, -100, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1e30}) {
            long cutoff = HistoryRetentionPolicy.cutoffTimestampSeconds(nowMillis, bad);
            assertEquals("invalid days must fall back to default retention",
                    nowSeconds - 7L * 86400L, cutoff);
            assertTrue("cutoff must not be in the future", cutoff < nowSeconds);
        }
    }
}
