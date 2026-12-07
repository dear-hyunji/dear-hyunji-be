package com.dearhyunji.planner.library.dto;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceAreaTest {

    @Test
    void dropsProvinceAndLotNumber() {
        assertThat(PlaceArea.from("강원특별자치도 강릉시 초당동 309-1")).isEqualTo("강릉시 초당동");
        assertThat(PlaceArea.from("서울 종로구 청운동 1-1")).isEqualTo("종로구 청운동");
        assertThat(PlaceArea.from("경기 성남시 분당구 정자동 178-1")).isEqualTo("성남시 분당구 정자동");
        assertThat(PlaceArea.from("강원 강릉시 사천면 산 12")).isEqualTo("강릉시 사천면");
    }

    @Test
    void fallsBackToWholeAddressWhenNothingRemains() {
        assertThat(PlaceArea.from("제주특별자치도")).isEqualTo("제주특별자치도");
        assertThat(PlaceArea.from("  강원 강릉시  ")).isEqualTo("강릉시");
        assertThat(PlaceArea.from(null)).isNull();
    }
}
