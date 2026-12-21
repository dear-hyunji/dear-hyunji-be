package com.dearhyunji.planner.businessstatus.matching;

/** 수백 m 안의 거리만 비교하므로 구면 haversine으로 충분하다. */
public final class GeoDistance {

    private static final double EARTH_RADIUS_METERS = 6_371_008.8;
    private static final double METERS_PER_DEGREE_LAT = Math.toRadians(1) * EARTH_RADIUS_METERS;

    private GeoDistance() {
    }

    public static double meters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** 반경 meters를 덮는 위도 차. 후보를 인덱스로 먼저 거르는 사각형에 쓴다. */
    public static double latitudeDelta(double meters) {
        return meters / METERS_PER_DEGREE_LAT;
    }

    /** 반경 meters를 덮는 경도 차. 위도가 높을수록 커진다. */
    public static double longitudeDelta(double meters, double latitude) {
        return meters / (METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(latitude)));
    }
}
