package com.yingsuo.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.yingsuo.route.RouteLoopMode;
import com.yingsuo.route.RoutePoint;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SimulationSessionControllerTest {

    private static RoutePoint p(double lng, double lat) {
        return RoutePoint.fromRaw(lng, lat, lng, lat);
    }

    private static final class FakeDispatcher implements SimulationSessionController.Dispatcher {
        final List<Runnable> queue = new ArrayList<>();

        @Override
        public void dispatch(Runnable task) {
            queue.add(task);
        }

        void flush() {
            List<Runnable> copy = new ArrayList<>(queue);
            queue.clear();
            for (Runnable r : copy) {
                r.run();
            }
        }
    }

    @Test
    public void commandsAreQueuedAndAppliedInOrder() {
        FakeDispatcher dispatcher = new FakeDispatcher();
        MockSessionStateMachine sm = new MockSessionStateMachine();
        SimulationSessionController controller = new SimulationSessionController(sm, dispatcher);
        final List<MockSessionSnapshot> results = new ArrayList<>();

        controller.startRoute(Arrays.asList(p(120.0, 30.0), p(120.001, 30.0)),
                5.0, RouteLoopMode.PING_PONG, 30.0,
                (snapshot, error) -> {
                    assertNull(error);
                    results.add(snapshot);
                });
        controller.pauseRoute((snapshot, error) -> results.add(snapshot));
        controller.tick(250L, (snapshot, error) -> results.add(snapshot));

        // 命令只入队，未 flush 前状态机不会变化
        assertEquals(3, dispatcher.queue.size());
        assertEquals(MockMode.IDLE, sm.getMode());

        dispatcher.flush();
        assertEquals(MockMode.ROUTE_PAUSED, sm.getMode()); // 全部命令按 FIFO 执行，tick 在 pause 下不改变模式
        assertEquals(3, results.size());
        assertNotNull(results.get(0));
        assertTrue(results.get(0).isRouteMode());
        assertEquals(MockMode.ROUTE_PAUSED, results.get(1).getMode());
        assertEquals(MockMode.ROUTE_PAUSED, results.get(2).getMode());
    }

    @Test
    public void failedCommandReportsErrorAndDoesNotBlockFollowingCommands() {
        FakeDispatcher dispatcher = new FakeDispatcher();
        MockSessionStateMachine sm = new MockSessionStateMachine();
        SimulationSessionController controller = new SimulationSessionController(sm, dispatcher);
        final List<RuntimeException> errors = new ArrayList<>();
        final List<MockSessionSnapshot> snapshots = new ArrayList<>();

        controller.startRoute(Arrays.asList(p(120.0, 30.0)), 5.0, RouteLoopMode.ONCE, 30.0,
                (snapshot, error) -> {
                    errors.add(error);
                    snapshots.add(snapshot);
                });
        controller.enterSinglePoint(120.0, 30.0, 50.0, 1.2,
                (snapshot, error) -> snapshots.add(snapshot));

        dispatcher.flush();
        assertEquals(1, errors.size());
        assertNotNull(errors.get(0));
        assertNull(snapshots.get(0));
        assertEquals(MockMode.SINGLE_POINT, sm.getMode());
        assertEquals(2, snapshots.size());
    }
}
