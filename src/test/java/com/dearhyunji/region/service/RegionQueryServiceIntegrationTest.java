package com.dearhyunji.region.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.util.List;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.region.domain.RegionType;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.service.port.RegionSnapshot;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest
class RegionQueryServiceIntegrationTest {

    @Autowired
    private RegionQueryService regionQueryService;

    @Test
    void returnsActiveRegionsAsOrderedTwoLevelTree() {
        List<RegionGroupResponse> regions = regionQueryService.getActiveRegionTree();

        assertThat(regions).hasSize(13);
        assertThat(regions).extracting(RegionGroupResponse::name)
                .startsWith("서울", "인천", "경기");
        assertThat(regions)
                .flatExtracting(RegionGroupResponse::travelZones)
                .hasSize(35);
    }

    @Test
    void 모든_여행권역에_포함된_시군구가_있고_한_시군구는_한_권역에만_있다() {
        List<RegionOptionResponse> zones = regionQueryService.getActiveRegionTree().stream()
                .flatMap(group -> group.travelZones().stream())
                .toList();

        assertThat(zones).allSatisfy(zone -> assertThat(zone.districts()).as(zone.code()).isNotEmpty());
        // 이름에 없던 구로·금천은 서남권, 시·도 전체 권역은 "전역" 한 줄이다.
        assertThat(zone(zones, "SEOUL_SW").districts())
                .containsExactly("양천구", "강서구", "구로구", "금천구", "영등포구", "동작구", "관악구");
        assertThat(zone(zones, "SEOUL_NE").districts()).doesNotContain("구로구", "영등포구");
        assertThat(zone(zones, "BUSAN_ALL").districts()).containsExactly("부산 전역");
        assertThat(zone(zones, "CHUNGNAM_CENTRAL").districts()).startsWith("대전 전역", "세종 전역", "공주시");
        // 서울 25개 구는 네 권역에 빠짐없이 한 번씩 들어간다.
        assertThat(zones.stream()
                .filter(zone -> zone.code().startsWith("SEOUL_"))
                .flatMap(zone -> zone.districts().stream()))
                .hasSize(25)
                .doesNotHaveDuplicates();
    }

    private static RegionOptionResponse zone(List<RegionOptionResponse> zones, String code) {
        return zones.stream().filter(zone -> zone.code().equals(code)).findFirst().orElseThrow();
    }

    @Test
    void returnsSnapshotForSelectableTravelZone() {
        RegionGroupResponse seoul = regionQueryService.getActiveRegionTree().stream()
                .filter(region -> region.name().equals("서울"))
                .findFirst()
                .orElseThrow();
        RegionOptionResponse southeast = seoul.travelZones().stream()
                .filter(region -> region.code().equals("SEOUL_SE"))
                .findFirst()
                .orElseThrow();

        RegionSnapshot snapshot = regionQueryService.getSelectableRegion(Long.parseLong(southeast.id()));

        assertThat(snapshot.code()).isEqualTo("SEOUL_SE");
        assertThat(snapshot.type()).isEqualTo(RegionType.TRAVEL_ZONE);
        assertThat(snapshot.parentName()).isEqualTo("서울");
        assertThat(snapshot.active()).isTrue();
    }

    @Test
    void rejectsRegionGroupAsSelectableRegion() {
        RegionGroupResponse seoul = regionQueryService.getActiveRegionTree().stream()
                .filter(region -> region.name().equals("서울"))
                .findFirst()
                .orElseThrow();

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> regionQueryService.getSelectableRegion(Long.parseLong(seoul.id())))
                .satisfies(exception -> assertThat(exception.errorCode())
                        .isEqualTo(RegionErrorCode.REGION_INVALID));
    }

    @Test
    void reportsMissingSelectableRegionAsInvalidInput() {
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> regionQueryService.getSelectableRegion(Long.MAX_VALUE))
                .satisfies(exception -> assertThat(exception.errorCode())
                        .isEqualTo(RegionErrorCode.REGION_INVALID));
    }

    @Test
    void reportsMissingRegionWithOwnedErrorCode() {
        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> regionQueryService.getRegion(Long.MAX_VALUE))
                .satisfies(exception -> assertThat(exception.errorCode())
                        .isEqualTo(RegionErrorCode.REGION_NOT_FOUND));
    }
}
