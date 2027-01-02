package com.yingsuo.service;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SnapshotRevisionGuardTest {

    @Test
    public void acceptsStrictlyIncreasingRevisionWithinEpoch() {
        SnapshotRevisionGuard guard = new SnapshotRevisionGuard();
        assertTrue(guard.shouldAccept(1L, 1L));
        assertTrue(guard.shouldAccept(1L, 2L));
        assertTrue(guard.shouldAccept(1L, 5L));
        // 乱序/重复旧 revision 被丢弃
        assertFalse(guard.shouldAccept(1L, 4L));
        assertFalse(guard.shouldAccept(1L, 5L));
        assertTrue(guard.shouldAccept(1L, 6L));
    }

    @Test
    public void acceptsNewerEpochAndRejectsOlderEpoch() {
        SnapshotRevisionGuard guard = new SnapshotRevisionGuard();
        assertTrue(guard.shouldAccept(2L, 1L));
        assertTrue(guard.shouldAccept(3L, 2L));
        assertFalse(guard.shouldAccept(2L, 99L));
        assertTrue(guard.shouldAccept(4L, 3L));

        guard.reset();
        assertTrue(guard.shouldAccept(4L, 3L));
    }

    @Test
    public void acceptsHealthChangeAtSameRevisionOnlyOnce() {
        SnapshotRevisionGuard guard = new SnapshotRevisionGuard();
        assertTrue(guard.shouldAccept(1L, 5L, ProviderHealth.Status.HEALTHY));
        assertFalse(guard.shouldAccept(1L, 5L, ProviderHealth.Status.HEALTHY));
        assertTrue(guard.shouldAccept(1L, 5L, ProviderHealth.Status.DEGRADED));
        assertFalse(guard.shouldAccept(1L, 5L, ProviderHealth.Status.DEGRADED));
        assertTrue(guard.shouldAccept(1L, 6L, ProviderHealth.Status.FAILED));
        assertFalse(guard.shouldAccept(1L, 5L, ProviderHealth.Status.HEALTHY));
    }
}
