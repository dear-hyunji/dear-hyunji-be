package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.businessstatus.matching.GeoDistance;
import com.dearhyunji.planner.businessstatus.sync.TmCoordinateConverter.LatLng;

class TmCoordinateConverterTest {

    // 2026-12-09 일반음식점 API 실제 응답: 서울 중구 소공로 63 신세계백화점 본점 입점 업소 좌표
    private static final String SHINSEGAE_X = "198263.90839194";
    private static final String SHINSEGAE_Y = "450960.762964932";
    // 카카오맵 신세계백화점 본점 위치
    private static final double SHINSEGAE_LAT = 37.5610;
    private static final double SHINSEGAE_LNG = 126.9810;

    @Test
    void 원천_좌표는_EPSG_5174로_바꿔야_실제_위치와_맞는다() {
        LatLng converted = new TmCoordinateConverter().toWgs84(SHINSEGAE_X, SHINSEGAE_Y).orElseThrow();
        LatLng wrongSystem = new TmCoordinateConverter(TmCoordinateConverter.EPSG_2097)
                .toWgs84(SHINSEGAE_X, SHINSEGAE_Y).orElseThrow();

        assertThat(distanceToShinsegae(converted)).isLessThan(30);
        // EPSG:2097로 읽으면 중부원점 경도 차이만큼(약 250m) 서쪽으로 어긋난다.
        assertThat(distanceToShinsegae(wrongSystem)).isGreaterThan(200);
    }

    @Test
    void 좌표가_비었거나_숫자가_아니면_비운다() {
        TmCoordinateConverter converter = new TmCoordinateConverter();

        assertThat(converter.toWgs84("", "")).isEmpty();
        assertThat(converter.toWgs84(null, "450960.7")).isEmpty();
        assertThat(converter.toWgs84("abc", "450960.7")).isEmpty();
    }

    private static double distanceToShinsegae(LatLng point) {
        return GeoDistance.meters(point.latitude().doubleValue(), point.longitude().doubleValue(),
                SHINSEGAE_LAT, SHINSEGAE_LNG);
    }
}
