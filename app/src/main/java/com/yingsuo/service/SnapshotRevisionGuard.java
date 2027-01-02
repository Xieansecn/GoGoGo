package com.yingsuo.service;

/**
 * 主线程快照分发防回退守卫：同一 sessionEpoch 内只接受严格更大的 revision，跨 epoch 只接受不回退的 epoch。
 */
public final class SnapshotRevisionGuard {
    private long mLastEpoch = Long.MIN_VALUE;
    private long mLastRevision = Long.MIN_VALUE;
    private ProviderHealth.Status mLastHealth = null;

    public synchronized boolean shouldAccept(long sessionEpoch, long revision) {
        if (sessionEpoch < mLastEpoch) {
            return false;
        }
        if (sessionEpoch == mLastEpoch && revision <= mLastRevision) {
            return false;
        }
        mLastEpoch = sessionEpoch;
        mLastRevision = revision;
        mLastHealth = null;
        return true;
    }

    /**
     * 兼容 Provider 健康状态变化：同一 revision 下仅当健康状态确实变化时允许再次分发。
     */
    public synchronized boolean shouldAccept(long sessionEpoch, long revision, ProviderHealth.Status health) {
        if (sessionEpoch < mLastEpoch) {
            return false;
        }
        if (sessionEpoch == mLastEpoch && revision < mLastRevision) {
            return false;
        }
        if (sessionEpoch == mLastEpoch && revision == mLastRevision) {
            if (health == mLastHealth) {
                return false;
            }
            mLastHealth = health;
            return true;
        }
        mLastEpoch = sessionEpoch;
        mLastRevision = revision;
        mLastHealth = health;
        return true;
    }

    public synchronized void reset() {
        mLastEpoch = Long.MIN_VALUE;
        mLastRevision = Long.MIN_VALUE;
        mLastHealth = null;
    }
}
