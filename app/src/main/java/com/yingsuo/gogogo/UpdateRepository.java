package com.yingsuo.gogogo;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 阶段 3：更新状态机与持久化。下载任务/下载 ID 跨 Activity 生命周期保存，页面只订阅状态。
 */
public final class UpdateRepository {
    public enum State {
        IDLE,
        CHECKING,
        UP_TO_DATE,
        AVAILABLE,
        DOWNLOADING,
        VERIFYING,
        READY_TO_INSTALL,
        ERROR
    }

    private static final String PREF = "update_repository_state";
    private static final String KEY_STATE = "state";
    private static final String KEY_DOWNLOAD_ID = "download_id";
    private static final String KEY_FILENAME = "filename";
    private static final String KEY_SHA_URL = "sha256_url";

    private final SharedPreferences mPrefs;
    private volatile State mState;

    public UpdateRepository(Context context) {
        mPrefs = context.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        try {
            mState = State.valueOf(mPrefs.getString(KEY_STATE, State.IDLE.name()));
        } catch (IllegalArgumentException e) {
            mState = State.IDLE;
        }
    }

    public State getState() {
        return mState;
    }

    public void setState(State state) {
        if (state == null) {
            return;
        }
        mState = state;
        mPrefs.edit().putString(KEY_STATE, state.name()).apply();
    }

    public void saveDownload(long downloadId, String filename, String sha256Url) {
        mPrefs.edit()
                .putLong(KEY_DOWNLOAD_ID, downloadId)
                .putString(KEY_FILENAME, filename)
                .putString(KEY_SHA_URL, sha256Url)
                .putString(KEY_STATE, State.DOWNLOADING.name())
                .apply();
        mState = State.DOWNLOADING;
    }

    public long getDownloadId() {
        return mPrefs.getLong(KEY_DOWNLOAD_ID, -1L);
    }

    public String getFilename() {
        return mPrefs.getString(KEY_FILENAME, null);
    }

    public String getSha256Url() {
        return mPrefs.getString(KEY_SHA_URL, null);
    }

    public void clearDownload() {
        mPrefs.edit()
                .remove(KEY_DOWNLOAD_ID)
                .remove(KEY_FILENAME)
                .remove(KEY_SHA_URL)
                .putString(KEY_STATE, State.IDLE.name())
                .apply();
        mState = State.IDLE;
    }
}
