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

        assertThat(regions).hasSize(18);
        assertThat(regions).extracting(RegionGroupResponse::name)
                .startsWith("강원특별자치도", "경기도", "경상남도");
        assertThat(regions)
                .flatExtracting(RegionGroupResponse::sigungu)
                .hasSize(300);
    }

    @Test
    void returnsSnapshotForSelectableSigungu() {
        RegionGroupResponse seoul = regionQueryService.getActiveRegionTree().stream()
                .filter(region -> region.name().equals("서울특별시"))
                .findFirst()
                .orElseThrow();
        RegionOptionResponse gangnam = seoul.sigungu().stream()
                .filter(region -> region.name().equals("강남구"))
                .findFirst()
                .orElseThrow();

        RegionSnapshot snapshot = regionQueryService.getSelectableRegion(Long.parseLong(gangnam.id()));

        assertThat(snapshot.code()).isEqualTo("1168000000");
        assertThat(snapshot.type()).isEqualTo(RegionType.SIGUNGU);
        assertThat(snapshot.parentName()).isEqualTo("서울특별시");
        assertThat(snapshot.active()).isTrue();
    }

    @Test
    void rejectsSidoAsSelectableRegion() {
        RegionGroupResponse seoul = regionQueryService.getActiveRegionTree().stream()
                .filter(region -> region.name().equals("서울특별시"))
                .findFirst()
                .orElseThrow();

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> regionQueryService.getSelectableRegion(Long.parseLong(seoul.id())))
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
