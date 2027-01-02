package com.yingsuo.service;

import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;

import java.util.List;
import java.util.concurrent.Callable;

/**
 * 模拟会话命令队列：所有状态机变更命令统一经 Dispatcher 串行投递，调用方通过回调拿到结果快照或错误，
 * 避免 Binder/通知/摇杆多入口并发修改状态机或静默丢弃命令。
 */
public final class SimulationSessionController {
    public interface Dispatcher {
        void dispatch(Runnable task);
    }

    public interface CommandCallback {
        void onResult(MockSessionSnapshot snapshot, RuntimeException error);
    }

    private final MockSessionStateMachine mStateMachine;
    private final Dispatcher mDispatcher;

    public SimulationSessionController(MockSessionStateMachine stateMachine, Dispatcher dispatcher) {
        if (stateMachine == null || dispatcher == null) {
            throw new IllegalArgumentException("stateMachine and dispatcher are required");
        }
        mStateMachine = stateMachine;
        mDispatcher = dispatcher;
    }

    public void enterSinglePoint(final double wgsLng, final double wgsLat, final double alt,
                                 final double speed, CommandCallback callback) {
        submit(() -> mStateMachine.enterSinglePoint(wgsLng, wgsLat, alt, speed), callback);
    }

    public void startRoute(final List<RoutePoint> points, final double speedMps,
                           final RouteLoopMode loopMode, final double alt, CommandCallback callback) {
        submit(() -> mStateMachine.startRoute(points, speedMps, loopMode, alt), callback);
    }

    public void pauseRoute(CommandCallback callback) {
        submit(mStateMachine::pauseRoute, callback);
    }

    public void resumeRoute(CommandCallback callback) {
        submit(mStateMachine::resumeRoute, callback);
    }

    public void setRouteSpeed(final double speedMps, CommandCallback callback) {
        submit(() -> mStateMachine.setRouteSpeed(speedMps), callback);
    }

    public void setRouteLoopMode(final RouteLoopMode loopMode, CommandCallback callback) {
        submit(() -> mStateMachine.setRouteLoopMode(loopMode), callback);
    }

    public void tick(final long deltaMs, CommandCallback callback) {
        submit(() -> mStateMachine.tick(deltaMs), callback);
    }

    public void applyJoystickDelta(final double speed, final double disLng, final double disLat,
                                   final float bearing, CommandCallback callback) {
        submit(() -> mStateMachine.applyJoystickDelta(speed, disLng, disLat, bearing), callback);
    }

    public void stopAll(CommandCallback callback) {
        submit(mStateMachine::stopAll, callback);
    }

    public void submit(final Callable<MockSessionSnapshot> command, final CommandCallback callback) {
        if (command == null) {
            throw new IllegalArgumentException("command is required");
        }
        mDispatcher.dispatch(() -> {
            MockSessionSnapshot snapshot = null;
            RuntimeException error = null;
            try {
                snapshot = command.call();
            } catch (RuntimeException e) {
                error = e;
            } catch (Exception e) {
                error = new IllegalStateException(e);
            }
            if (callback != null) {
                callback.onResult(snapshot, error);
            }
        });
    }
}
