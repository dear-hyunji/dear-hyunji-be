package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;

class PublicBusinessRecordMapperTest {

    private final PublicBusinessRecordMapper mapper = new PublicBusinessRecordMapper(new TmCoordinateConverter());

    @Test
    void 실제_응답_한_건을_적재용_값으로_바꾼다() {
        // 2026-12-09 일반음식점 API 실제 응답(필요한 필드만)
        Map<String, String> item = Map.ofEntries(
                Map.entry("MNG_NO", "5730000-101-2026-00486"),
                Map.entry("OPN_ATMY_GRP_CD", "5710000"),
                Map.entry("BPLC_NM", "1988평화숯불구이 청주강서점"),
                Map.entry("ROAD_NM_ADDR", "충청북도 청주시 흥덕구 강서로 118, 2층 205호 (강서동)"),
                Map.entry("LOTNO_ADDR", "충청북도 청주시 흥덕구 강서동 492"),
                Map.entry("SALS_STTS_CD", "01"),
                Map.entry("SALS_STTS_NM", "영업/정상"),
                Map.entry("CLSBIZ_YMD", ""),
                Map.entry("CRD_INFO_X", "238366.939977246"),
                Map.entry("CRD_INFO_Y", "347149.042118797"),
                Map.entry("DAT_UPDT_PNT", "2026-12-08 22:47:26"));

        PublicBusinessRecord record = mapper.map(item).orElseThrow();

        assertThat(record.managementNo()).isEqualTo("5730000-101-2026-00486");
        assertThat(record.status()).isEqualTo(BusinessLicenseStatus.OPEN);
        assertThat(record.statusCode()).isEqualTo("01");
        assertThat(record.closedDate()).isNull();
        assertThat(record.latitude().doubleValue()).isBetween(36.62, 36.63);
        assertThat(record.longitude().doubleValue()).isBetween(127.42, 127.44);
        assertThat(record.sourceUpdatedAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 22, 47, 26));
    }

    @Test
    void 폐업은_폐업일과_함께_CLOSED로_좌표가_없으면_비운다() {
        Map<String, String> item = new HashMap<>(Map.of(
                "MNG_NO", "3010000-101-2001-00001",
                "OPN_ATMY_GRP_CD", "3010000",
                "BPLC_NM", "폐업한 식당",
                "SALS_STTS_CD", "03",
                "SALS_STTS_NM", "폐업",
                "CLSBIZ_YMD", "2026-12-05",
                "CRD_INFO_X", "",
                "CRD_INFO_Y", "",
                "DAT_UPDT_PNT", "2026-12-06 01:00:00"));

        PublicBusinessRecord record = mapper.map(item).orElseThrow();

        assertThat(record.status()).isEqualTo(BusinessLicenseStatus.CLOSED);
        assertThat(record.closedDate()).isEqualTo(LocalDate.of(2026, 12, 5));
        assertThat(record.latitude()).isNull();
        assertThat(record.roadAddress()).isNull();
    }

    @Test
    void 관리번호나_갱신_시점이_없으면_적재하지_않는다() {
        assertThat(mapper.map(Map.of("BPLC_NM", "이름만", "OPN_ATMY_GRP_CD", "3010000",
                "DAT_UPDT_PNT", "2026-12-06 01:00:00"))).isEmpty();
        assertThat(mapper.map(Map.of("MNG_NO", "x", "BPLC_NM", "이름", "OPN_ATMY_GRP_CD", "3010000",
                "DAT_UPDT_PNT", "어제"))).isEmpty();
    }

    @Test
    void 상태명은_폐업_휴업_영업_순으로_묶고_나머지는_OTHER() {
        assertThat(BusinessLicenseStatus.fromSourceName("영업/정상")).isEqualTo(BusinessLicenseStatus.OPEN);
        assertThat(BusinessLicenseStatus.fromSourceName("휴업")).isEqualTo(BusinessLicenseStatus.SUSPENDED);
        assertThat(BusinessLicenseStatus.fromSourceName("폐업")).isEqualTo(BusinessLicenseStatus.CLOSED);
        assertThat(BusinessLicenseStatus.fromSourceName("취소/말소/만료/정지/중지")).isEqualTo(BusinessLicenseStatus.OTHER);
        assertThat(BusinessLicenseStatus.fromSourceName(null)).isEqualTo(BusinessLicenseStatus.OTHER);
    }
}
