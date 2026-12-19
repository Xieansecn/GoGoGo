package com.yingsuo.service;

import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MockSessionStateMachineTest {

    private static RoutePoint p(double wgsLng, double wgsLat) {
        return RoutePoint.fromRaw(wgsLng, wgsLat, wgsLng, wgsLat);
    }

    private static List<RoutePoint> sampleRoute() {
        return Arrays.asList(
                p(120.000, 30.000),
                p(120.001, 30.000),
                p(120.002, 30.000)
        );
    }

    @Test
    public void initialState_isIdleWithImmutableEmptyRoutePoints() {
        MockSessionStateMachine sm = new MockSessionStateMachine(117.0, 36.6, 55.0, 1.2);
        MockSessionSnapshot snap = sm.getSnapshot();

        assertEquals(MockMode.IDLE, snap.getMode());
        assertEquals(0L, snap.getSessionEpoch());
        assertEquals(MockTransitionReason.NONE, snap.getTransitionReason());
        assertFalse(snap.isActive());
        assertFalse(snap.isRouteMode());
        assertNull(snap.getRouteSnapshot());
        assertNotNull(snap.getRoutePoints());
        assertTrue(snap.getRoutePoints().isEmpty());
    }

    @Test
    public void enterSinglePoint_fromIdleAndTeleport_updatesModeAndEpoch() {
        MockSessionStateMachine sm = new MockSessionStateMachine(117.0, 36.6, 55.0, 1.2);

        MockSessionSnapshot startSnap = sm.enterSinglePoint(120.1, 30.2, 10.0, 1.5);
        assertEquals(MockMode.SINGLE_POINT, startSnap.getMode());
        assertEquals(MockTransitionReason.USER_START_SINGLE, startSnap.getTransitionReason());
        assertEquals(1L, startSnap.getSessionEpoch());
        assertTrue(startSnap.isActive());
        assertFalse(startSnap.isRouteMode());
        assertEquals(120.1, startSnap.getWgsLng(), 1e-9);
        assertEquals(30.2, startSnap.getWgsLat(), 1e-9);
        assertEquals(10.0, startSnap.getAlt(), 1e-9);
        assertEquals(1.5, startSnap.getSpeedMps(), 1e-9);
        assertEquals(0f, startSnap.getBearing(), 1e-6f);

        MockSessionSnapshot teleportSnap = sm.enterSinglePoint(121.3, 31.4, 20.0, 2.0);
        assertEquals(MockMode.SINGLE_POINT, teleportSnap.getMode());
        assertEquals(MockTransitionReason.USER_TELEPORT_SINGLE, teleportSnap.getTransitionReason());
        assertEquals(2L, teleportSnap.getSessionEpoch());
        assertEquals(121.3, teleportSnap.getWgsLng(), 1e-9);
        assertEquals(31.4, teleportSnap.getWgsLat(), 1e-9);
        assertEquals(20.0, teleportSnap.getAlt(), 1e-9);
        assertEquals(2.0, teleportSnap.getSpeedMps(), 1e-9);
    }

    @Test
    public void applyJoystickDelta_updatesInSinglePointAndIgnoresInIdleOrRoute() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        // IDLE 状态忽略摇杆增量
        MockSessionSnapshot idleAfterDelta = sm.applyJoystickDelta(3.0, 0.01, 0.01, 45.0);
        assertEquals(MockMode.IDLE, idleAfterDelta.getMode());
        assertEquals(120.0, idleAfterDelta.getWgsLng(), 1e-9);

        // SINGLE_POINT 状态生效
        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2);
        MockSessionSnapshot moved = sm.applyJoystickDelta(3.0, 0.01, 0.02, 90.0);
        assertEquals(3.0, moved.getSpeedMps(), 1e-9);
        assertEquals(90.0f, moved.getBearing(), 1e-5f);
        assertTrue(moved.getWgsLng() > 120.0);
        assertTrue(moved.getWgsLat() > 30.0);

        // ROUTE_RUNNING 状态忽略摇杆增量
        MockSessionSnapshot routeStart = sm.startRoute(sampleRoute(), 5.0, RouteLoopMode.PING_PONG, 50.0);
        MockSessionSnapshot afterDeltaInRoute = sm.applyJoystickDelta(9.0, 1.0, 1.0, 180.0);
        assertEquals(routeStart.getWgsLng(), afterDeltaInRoute.getWgsLng(), 1e-9);
        assertEquals(routeStart.getWgsLat(), afterDeltaInRoute.getWgsLat(), 1e-9);
        assertEquals(5.0, afterDeltaInRoute.getSpeedMps(), 1e-9);
    }

    @Test
    public void routeLifecycle_startPauseResumeSpeedLoopAndFinish() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        List<RoutePoint> points = sampleRoute();
        double totalMeters = RouteEngine.totalDistanceMeters(points);

        MockSessionSnapshot started = sm.startRoute(points, 10.0, RouteLoopMode.ONCE, 30.0);
        assertEquals(MockMode.ROUTE_RUNNING, started.getMode());
        assertEquals(MockTransitionReason.USER_START_ROUTE, started.getTransitionReason());
        assertEquals(1L, started.getSessionEpoch());
        assertTrue(started.isActive());
        assertTrue(started.isRouteMode());
        assertNotNull(started.getRouteSnapshot());
        assertEquals(3, started.getRoutePoints().size());

        MockSessionSnapshot paused = sm.pauseRoute();
        assertEquals(MockMode.ROUTE_PAUSED, paused.getMode());
        assertEquals(MockTransitionReason.USER_PAUSE_ROUTE, paused.getTransitionReason());
        assertEquals(0.0, paused.getSpeedMps(), 1e-9);

        // 暂停期间 tick 不推进
        MockSessionSnapshot duringPause = sm.tick(5000L);
        assertEquals(paused.getWgsLng(), duringPause.getWgsLng(), 1e-9);

        MockSessionSnapshot resumed = sm.resumeRoute();
        assertEquals(MockMode.ROUTE_RUNNING, resumed.getMode());
        assertEquals(MockTransitionReason.USER_RESUME_ROUTE, resumed.getTransitionReason());
        assertEquals(10.0, resumed.getSpeedMps(), 1e-9);

        MockSessionSnapshot spedUp = sm.setRouteSpeed(20.0);
        assertEquals(20.0, spedUp.getSpeedMps(), 1e-9);

        long finishMillis = Math.round(((totalMeters + 20.0) / 20.0) * 1000.0);
        MockSessionSnapshot finished = sm.tick(finishMillis);
        assertEquals(MockMode.ROUTE_FINISHED, finished.getMode());
        assertEquals(MockTransitionReason.ROUTE_FINISHED, finished.getTransitionReason());
        assertTrue(finished.isRouteMode());
        assertEquals(0.0, finished.getSpeedMps(), 1e-9);
    }

    @Test
    public void enterSinglePoint_preemptsAnyRouteState() {
        List<RoutePoint> points = sampleRoute();
        double totalMeters = RouteEngine.totalDistanceMeters(points);

        // 1. ROUTE_RUNNING 被抢占
        MockSessionStateMachine sm = new MockSessionStateMachine();
        MockSessionSnapshot routeSnap = sm.startRoute(points, 10.0, RouteLoopMode.PING_PONG, 30.0);
        sm.tick(1000L);
        MockSessionSnapshot preemptedFromRunning = sm.enterSinglePoint(116.4, 39.9, 45.0, 1.2);
        assertEquals(MockMode.SINGLE_POINT, preemptedFromRunning.getMode());
        assertEquals(MockTransitionReason.PREEMPTED_BY_SINGLE_POINT, preemptedFromRunning.getTransitionReason());
        assertEquals(routeSnap.getSessionEpoch() + 1L, preemptedFromRunning.getSessionEpoch());
        assertEquals(1.2, preemptedFromRunning.getSpeedMps(), 1e-9);
        assertEquals(0f, preemptedFromRunning.getBearing(), 1e-6f);
        assertNull(preemptedFromRunning.getRouteSnapshot());
        assertTrue(preemptedFromRunning.getRoutePoints().isEmpty());
        assertFalse(preemptedFromRunning.isRouteMode());

        // 2. ROUTE_PAUSED 被抢占
        MockSessionSnapshot pausedSnap = sm.startRoute(points, 10.0, RouteLoopMode.ONCE, 30.0);
        sm.pauseRoute();
        MockSessionSnapshot preemptedFromPaused = sm.enterSinglePoint(116.5, 39.8, 40.0, -1.0);
        assertEquals(MockMode.SINGLE_POINT, preemptedFromPaused.getMode());
        assertEquals(MockTransitionReason.PREEMPTED_BY_SINGLE_POINT, preemptedFromPaused.getTransitionReason());
        assertEquals(pausedSnap.getSessionEpoch() + 1L, preemptedFromPaused.getSessionEpoch());
        assertEquals(0.0, preemptedFromPaused.getSpeedMps(), 1e-9);
        assertEquals(0f, preemptedFromPaused.getBearing(), 1e-6f);

        // 3. ROUTE_FINISHED 被抢占
        MockSessionSnapshot finishedStart = sm.startRoute(points, 50.0, RouteLoopMode.ONCE, 30.0);
        sm.tick(Math.round(((totalMeters + 50.0) / 50.0) * 1000.0));
        assertEquals(MockMode.ROUTE_FINISHED, sm.getMode());
        MockSessionSnapshot preemptedFromFinished = sm.enterSinglePoint(116.6, 39.7, 35.0, 1.8);
        assertEquals(MockMode.SINGLE_POINT, preemptedFromFinished.getMode());
        assertEquals(MockTransitionReason.PREEMPTED_BY_SINGLE_POINT, preemptedFromFinished.getTransitionReason());
        assertEquals(finishedStart.getSessionEpoch() + 1L, preemptedFromFinished.getSessionEpoch());
    }

    @Test
    public void stopAll_resetsToIdleAndIncrementsEpoch() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        MockSessionSnapshot started = sm.startRoute(sampleRoute(), 5.0, RouteLoopMode.LOOP, 30.0);
        sm.tick(1000L);

        MockSessionSnapshot stopped = sm.stopAll();
        assertEquals(MockMode.IDLE, stopped.getMode());
        assertEquals(MockTransitionReason.USER_STOP_ALL, stopped.getTransitionReason());
        assertEquals(started.getSessionEpoch() + 1L, stopped.getSessionEpoch());
        assertFalse(stopped.isActive());
        assertFalse(stopped.isRouteMode());
        assertEquals(0.0, stopped.getSpeedMps(), 1e-9);
        assertEquals(0f, stopped.getBearing(), 1e-6f);
        assertNull(stopped.getRouteSnapshot());
        assertTrue(stopped.getRoutePoints().isEmpty());
    }

    @Test
    public void stopAll_thenImmediateRestart_incrementsEpochCleanly() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        sm.startRoute(sampleRoute(), 5.0, RouteLoopMode.PING_PONG, 30.0);
        MockSessionSnapshot stopped = sm.stopAll();
        assertEquals(MockMode.IDLE, stopped.getMode());

        MockSessionSnapshot restarted = sm.enterSinglePoint(120.5, 30.5, 15.0, 1.2);
        assertEquals(MockMode.SINGLE_POINT, restarted.getMode());
        assertEquals(MockTransitionReason.USER_START_SINGLE, restarted.getTransitionReason());
        assertEquals(stopped.getSessionEpoch() + 1L, restarted.getSessionEpoch());
        assertTrue(restarted.isActive());
        assertFalse(restarted.isRouteMode());
    }
}
