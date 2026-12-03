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
