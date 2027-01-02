package com.yingsuo.service;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class JoystickMotionTest {

    @Test
    public void deltaScalesWithSpeedDirectionAndDeltaMs() {
        double[] d = JoystickMotion.computeDelta(2.0, 1.0, 0.5, 200L);
        assertEquals(2.0 * 0.2 * 1.0 / 1000.0, d[0], 1e-12);
        assertEquals(2.0 * 0.2 * 0.5 / 1000.0, d[1], 1e-12);

        double[] longer = JoystickMotion.computeDelta(2.0, 1.0, 0.5, 400L);
        assertEquals(d[0] * 2.0, longer[0], 1e-12);
        assertEquals(d[1] * 2.0, longer[1], 1e-12);
    }

    @Test
    public void zeroOrInvalidInputsProduceNoMovement() {
        for (double[] d : new double[][]{
                JoystickMotion.computeDelta(0.0, 1.0, 1.0, 200L),
                JoystickMotion.computeDelta(-1.0, 1.0, 1.0, 200L),
                JoystickMotion.computeDelta(2.0, 1.0, 1.0, 0L),
                JoystickMotion.computeDelta(Double.NaN, 1.0, 1.0, 200L),
                JoystickMotion.computeDelta(2.0, 0.0, 0.0, 200L)
        }) {
            assertEquals(0.0, d[0], 0.0);
            assertEquals(0.0, d[1], 0.0);
        }
    }
}
