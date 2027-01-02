package com.yingsuo.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public class GeoPointTest {

    @Test
    public void parseValidDomesticPoint() {
        GeoPoint.ParseResult result = GeoPoint.parse("116.40", "39.90");
        assertEquals(GeoPoint.ParseError.NONE, result.getError());
        assertNotNull(result.getPoint());
        assertEquals(116.40, result.getPoint().getLongitude(), 1e-9);
        assertEquals(39.90, result.getPoint().getLatitude(), 1e-9);
    }

    @Test
    public void parseTrimsWhitespaceAndTimes() {
        GeoPoint.ParseResult result = GeoPoint.parse(" 116.40 ", "\t39.90\n");
        assertEquals(GeoPoint.ParseError.NONE, result.getError());
        assertNotNull(result.getPoint());
        assertEquals(116.40, result.getPoint().getLongitude(), 1e-9);
        assertEquals(39.90, result.getPoint().getLatitude(), 1e-9);
    }

    @Test
    public void parseAcceptsBoundaryValues() {
        assertEquals(GeoPoint.ParseError.NONE, GeoPoint.parse("180", "90").getError());
        assertEquals(GeoPoint.ParseError.NONE, GeoPoint.parse("-180", "-90").getError());
        assertEquals(GeoPoint.ParseError.NONE, GeoPoint.parse("0", "0").getError());
    }

    @Test
    public void parseRejectsEmptyNullAndMalformedText() {
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("", "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("116.40", "").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse(null, "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("116.40", null).getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("abc", "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("-", "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("1.2.3", "39.90").getError());
    }

    @Test
    public void parseRejectsNonFiniteValues() {
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("NaN", "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("116.40", "NaN").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("Infinity", "39.90").getError());
        assertEquals(GeoPoint.ParseError.INVALID_NUMBER, GeoPoint.parse("-Infinity", "39.90").getError());
        assertNull(GeoPoint.parse("NaN", "NaN").getPoint());
    }

    @Test
    public void parseRejectsOutOfRangeCoordinates() {
        assertEquals(GeoPoint.ParseError.LONGITUDE_OUT_OF_RANGE, GeoPoint.parse("180.1", "39.90").getError());
        assertEquals(GeoPoint.ParseError.LONGITUDE_OUT_OF_RANGE, GeoPoint.parse("-180.1", "39.90").getError());
        assertEquals(GeoPoint.ParseError.LATITUDE_OUT_OF_RANGE, GeoPoint.parse("116.40", "90.1").getError());
        assertEquals(GeoPoint.ParseError.LATITUDE_OUT_OF_RANGE, GeoPoint.parse("116.40", "-90.1").getError());
    }

    @Test
    public void constructorRejectsInvalidCoordinates() {
        try {
            new GeoPoint(181.0, 39.9);
            fail("expected IllegalArgumentException for out-of-range longitude");
        } catch (IllegalArgumentException expected) {
            // ok
        }
        try {
            new GeoPoint(116.4, Double.NaN);
            fail("expected IllegalArgumentException for NaN latitude");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void wgsToBd09UsesLongitudeLatitudeOrder() {
        // 正确传参：经度 116.40、纬度 39.90
        double[] bd = MapUtils.wgs2bd09(new GeoPoint(116.40, 39.90));
        assertEquals(116.412628, bd[0], 1e-4);
        assertEquals(39.907734, bd[1], 1e-4);
        assertTrue(bd[1] >= GeoPoint.MIN_LATITUDE && bd[1] <= GeoPoint.MAX_LATITUDE);
    }
}
