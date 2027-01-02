package com.yingsuo.route;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RouteEngineTest {

    private static RoutePoint p(double wgsLng, double wgsLat) {
        return RoutePoint.fromRaw(wgsLng, wgsLat, wgsLng, wgsLat);
    }

    @Test
    public void bearingDegrees_cardinalDirections() {
        assertEquals(0.0, RouteEngine.bearingDegrees(30.0, 120.0, 30.01, 120.0), 0.5);
        assertEquals(90.0, RouteEngine.bearingDegrees(30.0, 120.0, 30.0, 120.01), 0.5);
        assertEquals(180.0, RouteEngine.bearingDegrees(30.01, 120.0, 30.0, 120.0), 0.5);
        assertEquals(270.0, RouteEngine.bearingDegrees(30.0, 120.01, 30.0, 120.0), 0.5);
    }

    @Test
    public void onceMode_advancesProportionallyAndStopsAtEnd() {
        List<RoutePoint> points = Arrays.asList(
                p(120.000, 30.000),
                p(120.001, 30.000),
                p(120.002, 30.000)
        );
        double total = RouteEngine.totalDistanceMeters(points);
        assertTrue(total > 150.0);

        RouteEngine engine = new RouteEngine();
        engine.start(points, 10.0, RouteLoopMode.ONCE);

        long halfMillis = Math.round((total / 2.0 / 10.0) * 1000.0);
        RouteSnapshot mid = engine.step(halfMillis);
        assertTrue(mid.isRunning());
        assertFalse(mid.isFinished());
        assertEquals(0.5f, mid.getProgress(), 0.05f);
        assertEquals(90.0f, mid.getBearing(), 1.0f);

        engine.setSpeed(20.0);
        RouteSnapshot end = engine.step(halfMillis);
        assertTrue(end.isFinished());
        assertFalse(end.isRunning());
        assertEquals(0.0, end.getSpeedMps(), 1e-6);
        assertEquals(120.002, end.getWgsLng(), 1e-6);
        assertEquals(30.000, end.getWgsLat(), 1e-6);
    }

    @Test
    public void pingPongMode_reversesDirectionWithoutTeleport() {
        List<RoutePoint> points = Arrays.asList(
                p(120.000, 30.000),
                p(120.001, 30.000)
        );
        double segLen = RouteEngine.totalDistanceMeters(points);

        RouteEngine engine = new RouteEngine();
        engine.start(points, 10.0, RouteLoopMode.PING_PONG);

        long stepMillis = Math.round(((segLen + 15.0) / 10.0) * 1000.0);
        RouteSnapshot returning = engine.step(stepMillis);
        assertTrue(returning.isRunning());
        assertFalse(returning.isForward());
        assertEquals(270.0f, returning.getBearing(), 1.0f);
        assertEquals(0, returning.getLapCount());

        RouteSnapshot secondLap = engine.step(stepMillis);
        assertTrue(secondLap.isRunning());
        assertTrue(secondLap.isForward());
        assertEquals(90.0f, secondLap.getBearing(), 1.0f);
        assertEquals(1, secondLap.getLapCount());
    }

    @Test
    public void loopMode_incrementsLapAndLoopsBackToStart() {
        List<RoutePoint> points = Arrays.asList(
                p(120.000, 30.000),
                p(120.001, 30.000),
                p(120.001, 30.001)
        );
        RouteEngine engine = new RouteEngine();
        engine.start(points, 30.0, RouteLoopMode.LOOP);
        double effectiveTotal = engine.getSnapshot().getTotalMeters();

        long oneLapMillis = Math.round(((effectiveTotal + 5.0) / 30.0) * 1000.0);
        RouteSnapshot snap = engine.step(oneLapMillis);
        assertTrue(snap.isRunning());
        assertEquals(1, snap.getLapCount());
    }

    @Test
    public void pauseAndResume_preservesPositionAndProgress() {
        List<RoutePoint> points = Arrays.asList(
                p(120.000, 30.000),
                p(120.002, 30.000)
        );
        RouteEngine engine = new RouteEngine();
        engine.start(points, 10.0, RouteLoopMode.ONCE);
        RouteSnapshot beforePause = engine.step(2000);

        engine.pause();
        RouteSnapshot duringPause = engine.step(5000);
        assertTrue(duringPause.isPaused());
        assertFalse(duringPause.isRunning());
        assertEquals(beforePause.getWgsLng(), duringPause.getWgsLng(), 1e-9);
        assertEquals(beforePause.getProgress(), duringPause.getProgress(), 1e-6);

        engine.resume();
        RouteSnapshot afterResume = engine.step(2000);
        assertTrue(afterResume.isRunning());
        assertTrue(afterResume.getWgsLng() > beforePause.getWgsLng());
    }

    @Test(expected = IllegalArgumentException.class)
    public void startWithSinglePoint_throwsException() {
        RouteEngine engine = new RouteEngine();
        engine.start(Collections.singletonList(p(120.0, 30.0)), 1.2, RouteLoopMode.ONCE);
    }

    @Test
    public void pingPongReturn_exposesLegProgressAndOriginFraction() {
        List<RoutePoint> points = Arrays.asList(
                p(120.000, 30.000),
                p(120.000, 30.001),
                p(120.000, 30.002)
        );
        RouteEngine engine = new RouteEngine();
        engine.start(points, 10.0, RouteLoopMode.PING_PONG);
        RouteSnapshot forwardSnap = engine.getSnapshot();
        assertEquals(forwardSnap.getLegProgress(), forwardSnap.getProgress(), 1e-6f);
        assertEquals(forwardSnap.getLegProgress(), forwardSnap.getPositionFractionFromOrigin(), 1e-6f);

        RouteSnapshot returning = null;
        for (int i = 0; i < 2000; i++) {
            RouteSnapshot snap = engine.step(100L);
            if (!snap.isForward()) {
                returning = snap;
                break;
            }
        }
        assertTrue("PING_PONG should enter return leg", returning != null);
        assertEquals(returning.getLegProgress(), returning.getProgress(), 1e-6f);
        assertEquals(1.0f - returning.getLegProgress(), returning.getPositionFractionFromOrigin(), 1e-4f);
        assertTrue(returning.getPositionFractionFromOrigin() > returning.getLegProgress());
    }
}
