package com.yingsuo.service;

import com.yingsuo.route.RouteEngine;
import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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

        MockSessionSnapshot idleAfterDelta = sm.applyJoystickDelta(3.0, 0.01, 0.01, 45.0);
        assertEquals(MockMode.IDLE, idleAfterDelta.getMode());
        assertEquals(120.0, idleAfterDelta.getWgsLng(), 1e-9);

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2);
        MockSessionSnapshot moved = sm.applyJoystickDelta(3.0, 0.01, 0.02, 90.0);
        assertEquals(3.0, moved.getSpeedMps(), 1e-9);
        assertEquals(90.0f, moved.getBearing(), 1e-5f);
        assertTrue(moved.getWgsLng() > 120.0);
        assertTrue(moved.getWgsLat() > 30.0);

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

        MockSessionSnapshot pausedSnap = sm.startRoute(points, 10.0, RouteLoopMode.ONCE, 30.0);
        sm.pauseRoute();
        MockSessionSnapshot preemptedFromPaused = sm.enterSinglePoint(116.5, 39.8, 40.0, -1.0);
        assertEquals(MockMode.SINGLE_POINT, preemptedFromPaused.getMode());
        assertEquals(MockTransitionReason.PREEMPTED_BY_SINGLE_POINT, preemptedFromPaused.getTransitionReason());
        assertEquals(pausedSnap.getSessionEpoch() + 1L, preemptedFromPaused.getSessionEpoch());
        assertEquals(0.0, preemptedFromPaused.getSpeedMps(), 1e-9);
        assertEquals(0f, preemptedFromPaused.getBearing(), 1e-6f);

        MockSessionSnapshot finishedStart = sm.startRoute(points, 30.0, RouteLoopMode.ONCE, 30.0);
        sm.tick(Math.round(((totalMeters + 30.0) / 30.0) * 1000.0));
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

    @Test
    public void startRoute_rejectsNullOrTooFewPoints_andKeepsStateUnchanged() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);
        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2);
        MockSessionSnapshot before = sm.getSnapshot();

        try {
            sm.startRoute(null, 5.0, RouteLoopMode.ONCE, 30.0);
            fail("null 轨迹应当抛出 IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
        }

        try {
            sm.startRoute(Collections.singletonList(p(120.0, 30.0)), 5.0, RouteLoopMode.ONCE, 30.0);
            fail("单点轨迹应当抛出 IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
        }

        MockSessionSnapshot after = sm.getSnapshot();
        assertEquals(MockMode.SINGLE_POINT, after.getMode());
        assertEquals(before.getSessionEpoch(), after.getSessionEpoch());
        assertEquals(before.getTransitionReason(), after.getTransitionReason());
        assertEquals(before.getSpeedMps(), after.getSpeedMps(), 1e-9);
        assertNull(after.getRouteSnapshot());
        assertTrue(after.getRoutePoints().isEmpty());
    }

    @Test
    public void startRoute_clampsSpeedToEngineMinimum() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        MockSessionSnapshot started = sm.startRoute(sampleRoute(), 0.0, RouteLoopMode.ONCE, 30.0);

        assertEquals(MockMode.ROUTE_RUNNING, started.getMode());
        assertEquals(RouteEngine.MIN_SPEED_MPS, started.getSpeedMps(), 1e-9);
    }

    @Test
    public void pauseResumeAndSpeed_areNoOpsOutsideMatchingRouteState() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        MockSessionSnapshot idle = sm.getSnapshot();
        assertEquals(MockMode.IDLE, sm.pauseRoute().getMode());
        assertEquals(MockMode.IDLE, sm.resumeRoute().getMode());
        MockSessionSnapshot idleAfterSpeed = sm.setRouteSpeed(20.0);
        assertEquals(MockMode.IDLE, idleAfterSpeed.getMode());
        assertEquals(0.0, idleAfterSpeed.getSpeedMps(), 1e-9);
        assertEquals(idle.getSessionEpoch(), sm.getSessionEpoch());
        assertEquals(MockTransitionReason.NONE, sm.getSnapshot().getTransitionReason());

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.5);
        MockSessionSnapshot single = sm.getSnapshot();
        assertEquals(MockMode.SINGLE_POINT, sm.pauseRoute().getMode());
        assertEquals(MockMode.SINGLE_POINT, sm.resumeRoute().getMode());
        MockSessionSnapshot singleAfterSpeed = sm.setRouteSpeed(20.0);
        assertEquals(MockMode.SINGLE_POINT, singleAfterSpeed.getMode());
        assertEquals(1.5, singleAfterSpeed.getSpeedMps(), 1e-9);
        assertEquals(single.getSessionEpoch(), sm.getSessionEpoch());

        sm.startRoute(sampleRoute(), 10.0, RouteLoopMode.ONCE, 30.0);
        MockSessionSnapshot running = sm.getSnapshot();
        MockSessionSnapshot afterResume = sm.resumeRoute();
        assertEquals(MockMode.ROUTE_RUNNING, afterResume.getMode());
        assertEquals(running.getTransitionReason(), afterResume.getTransitionReason());
        assertEquals(10.0, afterResume.getSpeedMps(), 1e-9);

        sm.pauseRoute();
        MockSessionSnapshot paused = sm.getSnapshot();
        MockSessionSnapshot afterPause = sm.pauseRoute();
        assertEquals(MockMode.ROUTE_PAUSED, afterPause.getMode());
        assertEquals(paused.getTransitionReason(), afterPause.getTransitionReason());
        assertEquals(0.0, afterPause.getSpeedMps(), 1e-9);
    }

    @Test
    public void tick_isIgnoredOutsideRouteRunning() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        MockSessionSnapshot idle = sm.tick(5000L);
        assertEquals(MockMode.IDLE, idle.getMode());
        assertEquals(120.0, idle.getWgsLng(), 1e-9);
        assertEquals(30.0, idle.getWgsLat(), 1e-9);

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.5);
        MockSessionSnapshot single = sm.tick(5000L);
        assertEquals(MockMode.SINGLE_POINT, single.getMode());
        assertEquals(120.0, single.getWgsLng(), 1e-9);
        assertEquals(30.0, single.getWgsLat(), 1e-9);

        List<RoutePoint> points = sampleRoute();
        double totalMeters = RouteEngine.totalDistanceMeters(points);
        sm.startRoute(points, 30.0, RouteLoopMode.ONCE, 30.0);
        MockSessionSnapshot finished = sm.tick(Math.round(((totalMeters + 30.0) / 30.0) * 1000.0));
        assertEquals(MockMode.ROUTE_FINISHED, finished.getMode());

        MockSessionSnapshot afterExtraTick = sm.tick(5000L);
        assertEquals(MockMode.ROUTE_FINISHED, afterExtraTick.getMode());
        assertEquals(finished.getWgsLng(), afterExtraTick.getWgsLng(), 1e-9);
        assertEquals(finished.getWgsLat(), afterExtraTick.getWgsLat(), 1e-9);
        assertEquals(finished.getSessionEpoch(), afterExtraTick.getSessionEpoch());
    }

    @Test
    public void setRouteSpeed_afterRouteFinished_doesNotReviveSpeed() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        List<RoutePoint> points = sampleRoute();
        double totalMeters = RouteEngine.totalDistanceMeters(points);
        sm.startRoute(points, 30.0, RouteLoopMode.ONCE, 30.0);
        sm.tick(Math.round(((totalMeters + 30.0) / 30.0) * 1000.0));
        assertEquals(MockMode.ROUTE_FINISHED, sm.getMode());

        MockSessionSnapshot afterSpeed = sm.setRouteSpeed(20.0);
        assertEquals(MockMode.ROUTE_FINISHED, afterSpeed.getMode());
        assertEquals(0.0, afterSpeed.getSpeedMps(), 1e-9);
        assertNotNull(afterSpeed.getRouteSnapshot());
        assertFalse(afterSpeed.getRouteSnapshot().isRunning());
    }

    @Test
    public void setRouteLoopMode_appliesInRouteModeAndIgnoresNullOrNonRoute() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        sm.startRoute(sampleRoute(), 10.0, RouteLoopMode.ONCE, 30.0);

        MockSessionSnapshot switched = sm.setRouteLoopMode(RouteLoopMode.LOOP);
        assertEquals(MockMode.ROUTE_RUNNING, switched.getMode());
        assertNotNull(switched.getRouteSnapshot());
        assertEquals(RouteLoopMode.LOOP, switched.getRouteSnapshot().getLoopMode());

        MockSessionSnapshot nullMode = sm.setRouteLoopMode(null);
        assertEquals(RouteLoopMode.LOOP, nullMode.getRouteSnapshot().getLoopMode());

        sm.stopAll();
        MockSessionSnapshot idle = sm.setRouteLoopMode(RouteLoopMode.PING_PONG);
        assertEquals(MockMode.IDLE, idle.getMode());
        assertNull(idle.getRouteSnapshot());
    }

    @Test
    public void setDefaultSingleSpeedMps_clampsAndOnlyAppliesInSinglePoint() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        sm.setDefaultSingleSpeedMps(5.0);
        assertEquals(0.0, sm.getSnapshot().getSpeedMps(), 1e-9);

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2);
        sm.setDefaultSingleSpeedMps(5.0);
        assertEquals(5.0, sm.getSnapshot().getSpeedMps(), 1e-9);

        sm.setDefaultSingleSpeedMps(-3.0);
        assertEquals(0.0, sm.getSnapshot().getSpeedMps(), 1e-9);

        sm.startRoute(sampleRoute(), 10.0, RouteLoopMode.ONCE, 30.0);
        sm.setDefaultSingleSpeedMps(8.0);
        assertEquals(10.0, sm.getSnapshot().getSpeedMps(), 1e-9);
    }

    @Test
    public void applyJoystickDelta_clampsNegativeSpeedAndSkipsLongitudeNearPoles() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2);
        MockSessionSnapshot clamped = sm.applyJoystickDelta(-5.0, 0.01, 0.01, 45.0);
        assertEquals(0.0, clamped.getSpeedMps(), 1e-9);

        sm.enterSinglePoint(120.0, 90.0, 50.0, 1.2);
        MockSessionSnapshot nearPole = sm.applyJoystickDelta(3.0, 0.01, 0.01, 90.0);
        assertEquals(120.0, nearPole.getWgsLng(), 1e-9);
        assertEquals(90.0, nearPole.getWgsLat(), 1e-9);
        assertEquals(3.0, nearPole.getSpeedMps(), 1e-9);
        assertEquals(90.0f, nearPole.getBearing(), 1e-5f);
    }

    @Test
    public void stopAll_fromIdleAndSinglePoint_staysIdleAndClearsMotionState() {
        MockSessionStateMachine sm = new MockSessionStateMachine(120.0, 30.0, 50.0, 1.2);

        MockSessionSnapshot idleStop = sm.stopAll();
        assertEquals(MockMode.IDLE, idleStop.getMode());
        assertEquals(1L, idleStop.getSessionEpoch());
        assertEquals(MockTransitionReason.USER_STOP_ALL, idleStop.getTransitionReason());
        assertFalse(idleStop.isActive());

        sm.enterSinglePoint(120.0, 30.0, 50.0, 1.5);
        sm.applyJoystickDelta(3.0, 0.01, 0.01, 90.0);
        MockSessionSnapshot stopped = sm.stopAll();
        assertEquals(MockMode.IDLE, stopped.getMode());
        assertEquals(0.0, stopped.getSpeedMps(), 1e-9);
        assertEquals(0f, stopped.getBearing(), 1e-6f);
        assertNull(stopped.getRouteSnapshot());
        assertTrue(stopped.getRoutePoints().isEmpty());
        assertFalse(stopped.isActive());
    }

    @Test
    public void routeSpeedIsNormalizedToSingleSharedBounds() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        sm.startRoute(sampleRoute(), 120.0, RouteLoopMode.ONCE, 30.0);
        assertEquals(RouteEngine.MAX_SPEED_MPS, sm.getSnapshot().getSpeedMps(), 1e-9);

        MockSessionSnapshot tooHigh = sm.setRouteSpeed(1000.0);
        assertEquals(RouteEngine.MAX_SPEED_MPS, tooHigh.getSpeedMps(), 1e-9);

        MockSessionSnapshot negative = sm.setRouteSpeed(-5.0);
        assertEquals(RouteEngine.MIN_SPEED_MPS, negative.getSpeedMps(), 1e-9);

        MockSessionSnapshot zero = sm.setRouteSpeed(0.0);
        assertEquals(RouteEngine.MIN_SPEED_MPS, zero.getSpeedMps(), 1e-9);

        MockSessionSnapshot nan = sm.setRouteSpeed(Double.NaN);
        assertEquals(RouteEngine.MIN_SPEED_MPS, nan.getSpeedMps(), 1e-9);

        MockSessionSnapshot normal = sm.setRouteSpeed(12.5);
        assertEquals(12.5, normal.getSpeedMps(), 1e-9);
    }

    @Test
    public void revisionStrictlyIncreasesOnEveryStateChange() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        long initial = sm.getSnapshot().getRevision();

        MockSessionSnapshot started = sm.startRoute(sampleRoute(), 5.0, RouteLoopMode.PING_PONG, 30.0);
        long r1 = started.getRevision();
        assertTrue(r1 > initial);

        MockSessionSnapshot sameState = sm.getSnapshot();
        assertEquals(r1, sameState.getRevision());

        long r2 = sm.setRouteSpeed(8.0).getRevision();
        assertTrue(r2 > r1);
        long r3 = sm.pauseRoute().getRevision();
        assertTrue(r3 > r2);
        long r4 = sm.resumeRoute().getRevision();
        assertTrue(r4 > r3);
        long r5 = sm.tick(200L).getRevision();
        assertTrue(r5 > r4);
        long r6 = sm.setRouteLoopMode(RouteLoopMode.LOOP).getRevision();
        assertTrue(r6 > r5);
        long r7 = sm.stopAll().getRevision();
        assertTrue(r7 > r6);
        long r8 = sm.enterSinglePoint(120.0, 30.0, 50.0, 1.2).getRevision();
        assertTrue(r8 > r7);
        long r9 = sm.applyJoystickDelta(2.0, 0.001, 0.001, 45.0).getRevision();
        assertTrue(r9 > r8);
        // 无状态变化时 revision 不增加
        assertEquals(r9, sm.setRouteSpeed(5.0).getRevision());
    }

    @Test
    public void snapshotsShareImmutableRoutePointsReference() {
        MockSessionStateMachine sm = new MockSessionStateMachine();
        sm.startRoute(sampleRoute(), 5.0, RouteLoopMode.ONCE, 30.0);
        MockSessionSnapshot a = sm.getSnapshot();
        MockSessionSnapshot b = sm.tick(200L);
        assertSame(a.getRoutePoints(), b.getRoutePoints());
        assertFalse(a.getRoutePoints().isEmpty());
    }

    @Test
    public void applyJoystickDeltaWrapsLongitudeAndClampsLatitude() {
        MockSessionStateMachine sm = new MockSessionStateMachine(179.9999, 0.0, 10.0, 1.2);
        sm.enterSinglePoint(179.9999, 0.0, 10.0, 1.2);
        MockSessionSnapshot crossed = sm.applyJoystickDelta(1.0, 200.0, 0.0, 90.0);
        assertTrue(crossed.getWgsLng() < 0.0 && crossed.getWgsLng() >= -180.0);
        assertTrue(crossed.getWgsLat() >= -90.0 && crossed.getWgsLat() <= 90.0);

        MockSessionStateMachine polar = new MockSessionStateMachine(120.0, 89.999, 10.0, 1.2);
        polar.enterSinglePoint(120.0, 89.999, 10.0, 1.2);
        MockSessionSnapshot clamped = polar.applyJoystickDelta(1.0, 0.0, 1000.0, 0.0);
        assertEquals(90.0, clamped.getWgsLat(), 1e-9);

        assertEquals(180.0, MockSessionStateMachine.normalizeLongitude(180.0), 1e-9);
        assertEquals(-180.0, MockSessionStateMachine.normalizeLongitude(-180.0), 1e-9);
        assertEquals(-179.9, MockSessionStateMachine.normalizeLongitude(180.1), 1e-9);
        assertEquals(179.9, MockSessionStateMachine.normalizeLongitude(-180.1), 1e-9);
        assertEquals(-90.0, MockSessionStateMachine.clampLatitude(-120.0), 1e-9);
        assertEquals(90.0, MockSessionStateMachine.clampLatitude(120.0), 1e-9);
    }
}
