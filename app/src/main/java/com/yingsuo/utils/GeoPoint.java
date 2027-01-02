package com.yingsuo.utils;

/**
 * 经纬度值对象：显式区分经度与纬度，避免 double[] 下标顺序约定导致的传参颠倒。
 */
public final class GeoPoint {
    public static final double MIN_LONGITUDE = -180.0;
    public static final double MAX_LONGITUDE = 180.0;
    public static final double MIN_LATITUDE = -90.0;
    public static final double MAX_LATITUDE = 90.0;

    private final double mLongitude;
    private final double mLatitude;

    public GeoPoint(double longitude, double latitude) {
        if (!isValidLongitude(longitude)) {
            throw new IllegalArgumentException("invalid longitude: " + longitude);
        }
        if (!isValidLatitude(latitude)) {
            throw new IllegalArgumentException("invalid latitude: " + latitude);
        }
        mLongitude = longitude;
        mLatitude = latitude;
    }

    public double getLongitude() {
        return mLongitude;
    }

    public double getLatitude() {
        return mLatitude;
    }

    public static boolean isValidLongitude(double longitude) {
        return Double.isFinite(longitude)
                && longitude >= MIN_LONGITUDE
                && longitude <= MAX_LONGITUDE;
    }

    public static boolean isValidLatitude(double latitude) {
        return Double.isFinite(latitude)
                && latitude >= MIN_LATITUDE
                && latitude <= MAX_LATITUDE;
    }

    public enum ParseError {
        NONE,
        INVALID_NUMBER,
        LONGITUDE_OUT_OF_RANGE,
        LATITUDE_OUT_OF_RANGE
    }

    public static final class ParseResult {
        private final GeoPoint mPoint;
        private final ParseError mError;

        private ParseResult(GeoPoint point, ParseError error) {
            mPoint = point;
            mError = error;
        }

        public GeoPoint getPoint() {
            return mPoint;
        }

        public ParseError getError() {
            return mError;
        }
    }

    /**
     * 解析用户输入的经度、纬度文本，拒绝非法数字、NaN/Infinity 以及越界值。
     */
    public static ParseResult parse(String longitudeText, String latitudeText) {
        if (longitudeText == null || latitudeText == null) {
            return new ParseResult(null, ParseError.INVALID_NUMBER);
        }
        double longitude;
        double latitude;
        try {
            longitude = Double.parseDouble(longitudeText.trim());
            latitude = Double.parseDouble(latitudeText.trim());
        } catch (NumberFormatException e) {
            return new ParseResult(null, ParseError.INVALID_NUMBER);
        }
        if (!Double.isFinite(longitude) || !Double.isFinite(latitude)) {
            return new ParseResult(null, ParseError.INVALID_NUMBER);
        }
        if (!isValidLongitude(longitude)) {
            return new ParseResult(null, ParseError.LONGITUDE_OUT_OF_RANGE);
        }
        if (!isValidLatitude(latitude)) {
            return new ParseResult(null, ParseError.LATITUDE_OUT_OF_RANGE);
        }
        return new ParseResult(new GeoPoint(longitude, latitude), ParseError.NONE);
    }
}
