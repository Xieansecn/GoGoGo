package com.yingsuo.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import androidx.annotation.NonNull;

import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * 阶段 2：模拟服务客户端仓库。统一管理 ServiceConnection、连接状态与快照订阅，
 * 页面只通过本类发命令和接收状态，不再自行维护 Binder 连接。
 */
public final class SimulationClientRepository {
    public enum ConnectionState {
        DISCONNECTED,
        CONNECTING,
        CONNECTED
    }

    public interface Listener {
        void onConnectionStateChanged(@NonNull ConnectionState state);

        void onSessionStateChanged(@NonNull MockSessionSnapshot snapshot);
    }

    private final Context mAppContext;
    private final CopyOnWriteArraySet<Listener> mListeners = new CopyOnWriteArraySet<>();
    private volatile ConnectionState mState = ConnectionState.DISCONNECTED;
    private volatile ServiceGo.ServiceGoBinder mBinder;

    private final ServiceGo.SessionStateListener mSessionListener = snapshot -> {
        for (Listener listener : mListeners) {
            listener.onSessionStateChanged(snapshot);
        }
    };

    private final ServiceConnection mConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            mBinder = (ServiceGo.ServiceGoBinder) service;
            mBinder.addSessionListener(mSessionListener);
            setState(ConnectionState.CONNECTED);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            mBinder = null;
            setState(ConnectionState.DISCONNECTED);
        }
    };

    public SimulationClientRepository(@NonNull Context context) {
        mAppContext = context.getApplicationContext();
    }

    public ConnectionState getConnectionState() {
        return mState;
    }

    public void addListener(@NonNull Listener listener) {
        mListeners.add(listener);
        listener.onConnectionStateChanged(mState);
        MockSessionSnapshot current = getLatestSnapshot();
        if (current != null && mState == ConnectionState.CONNECTED) {
            listener.onSessionStateChanged(current);
        }
    }

    public void removeListener(@NonNull Listener listener) {
        mListeners.remove(listener);
    }

    public void connect() {
        if (mState != ConnectionState.DISCONNECTED) {
            return;
        }
        setState(ConnectionState.CONNECTING);
        Intent intent = new Intent(mAppContext, ServiceGo.class);
        boolean bound = mAppContext.bindService(intent, mConnection, Context.BIND_AUTO_CREATE);
        if (!bound) {
            setState(ConnectionState.DISCONNECTED);
        }
    }

    public void disconnect() {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder != null) {
            binder.removeSessionListener(mSessionListener);
        }
        if (mState != ConnectionState.DISCONNECTED) {
            try {
                mAppContext.unbindService(mConnection);
            } catch (IllegalArgumentException ignored) {
            }
        }
        mBinder = null;
        setState(ConnectionState.DISCONNECTED);
    }

    public MockSessionSnapshot getLatestSnapshot() {
        ServiceGo.ServiceGoBinder binder = mBinder;
        return binder != null ? binder.getSessionSnapshot() : null;
    }

    private void setState(ConnectionState state) {
        mState = state;
        for (Listener listener : mListeners) {
            listener.onConnectionStateChanged(state);
        }
    }

    public boolean setPosition(double wgsLng, double wgsLat, double alt) {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.setPosition(wgsLng, wgsLat, alt);
        return true;
    }

    public boolean startRoute(List<RoutePoint> points, double speedMps, RouteLoopMode loopMode, double alt) {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null || points == null || points.size() < 2) {
            return false;
        }
        binder.startRoute(new ArrayList<>(points), speedMps, loopMode, alt);
        return true;
    }

    public boolean pauseRoute() {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.pauseRoute();
        return true;
    }

    public boolean resumeRoute() {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.resumeRoute();
        return true;
    }

    public boolean setRouteSpeed(double speedMps) {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.setRouteSpeed(speedMps);
        return true;
    }

    public boolean setRouteLoopMode(RouteLoopMode loopMode) {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.setRouteLoopMode(loopMode);
        return true;
    }

    public boolean stopSimulation() {
        ServiceGo.ServiceGoBinder binder = mBinder;
        if (binder == null) {
            return false;
        }
        binder.stopSimulation();
        return true;
    }
}
