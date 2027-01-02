package com.yingsuo.service;

import android.content.Context;
import android.provider.Settings;

import com.yingsuo.joystick.JoyStick;

/**
 * 悬浮摇杆生命周期管理器（D5）：无悬浮窗权限时返回 null 不阻断核心模拟；权限被撤销时可安全清理。
 */
public final class OverlayController {
    private JoyStick mJoyStick;

    public JoyStick ensureCreated(Context context, JoyStick.JoyStickClickListener listener) {
        if (!Settings.canDrawOverlays(context)) {
            return null;
        }
        if (mJoyStick == null) {
            mJoyStick = new JoyStick(context);
            mJoyStick.setListener(listener);
        }
        return mJoyStick;
    }

    public void show() {
        if (mJoyStick != null) {
            mJoyStick.show();
        }
    }

    public JoyStick get() {
        return mJoyStick;
    }

    public void destroy() {
        if (mJoyStick != null) {
            mJoyStick.destroy();
            mJoyStick = null;
        }
    }

    public void syncPermission(Context context) {
        if (mJoyStick != null && !Settings.canDrawOverlays(context)) {
            destroy();
        }
    }
}
