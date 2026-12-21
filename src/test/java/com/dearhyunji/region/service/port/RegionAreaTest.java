package com.dearhyunji.region.service.port;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

class RegionAreaTest {

    private final RegionArea seoulSouthwest = new RegionArea(Set.of(), Set.of("서울 구로구", "서울 영등포구"));
    private final RegionArea daejeonSejong = new RegionArea(Set.of("대전", "세종"), Set.of("충남 공주시"));
    private final RegionArea gyeonggiSouth = new RegionArea(Set.of(), Set.of("경기 수원시"));
    private final RegionArea sokcho = new RegionArea(Set.of(), Set.of("강원 고성군"));

    @Test
    void 카카오_주소의_시도와_시군구로_권역_안인지_판단한다() {
        assertThat(seoulSouthwest.contains("서울 구로구 구로동 1")).contains(true);
        assertThat(seoulSouthwest.contains("서울특별시 영등포구 여의대로 24")).contains(true);
        assertThat(seoulSouthwest.contains("서울 성동구 성수동1가 1")).contains(false);
        // 구가 있는 시는 시 단위로 본다.
        assertThat(gyeonggiSouth.contains("경기 수원시 장안구 정자동 1")).contains(true);
        assertThat(gyeonggiSouth.contains("경기도 성남시 분당구 정자동 1")).contains(false);
    }

    @Test
    void 시도_전체_권역과_긴_시도_이름과_같은_이름의_다른_시도_군을_구분한다() {
        assertThat(daejeonSejong.contains("세종특별자치시 한누리대로 2130")).contains(true);
        assertThat(daejeonSejong.contains("대전 유성구 봉명동 1")).contains(true);
        assertThat(daejeonSejong.contains("충청남도 공주시 웅진동 1")).contains(true);
        assertThat(daejeonSejong.contains("충남 논산시 1")).contains(false);
        assertThat(sokcho.contains("강원특별자치도 고성군 토성면 1")).contains(true);
        assertThat(sokcho.contains("경남 고성군 고성읍 1")).contains(false);
    }

    @Test
    void 주소가_없거나_시도를_읽을_수_없으면_판단하지_않는다() {
        assertThat(seoulSouthwest.contains(null)).isEqualTo(Optional.empty());
        assertThat(seoulSouthwest.contains("  ")).isEqualTo(Optional.empty());
        assertThat(seoulSouthwest.contains("Seoul Guro-gu")).isEqualTo(Optional.empty());
    }

    @Test
    void 시도_이름을_짧은_이름으로_바꾼다() {
        assertThat(RegionArea.shortSido("서울특별시")).contains("서울");
        assertThat(RegionArea.shortSido("전북특별자치도")).contains("전북");
        assertThat(RegionArea.shortSido("전라남도")).contains("전남");
        assertThat(RegionArea.shortSido("경상북도")).contains("경북");
        assertThat(RegionArea.shortSido("제주특별자치도")).contains("제주");
        assertThat(RegionArea.shortSido("구로구")).isEmpty();
    }
}
