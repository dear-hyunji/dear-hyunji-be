package com.dearhyunji.planner.businessstatus.sync;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.sync.TmCoordinateConverter.LatLng;

/**
 * 인허가 API 응답 item 한 건(필드명 → 문자열)을 적재용 값으로 바꾼다.
 * 필드명은 2026-12-09 일반음식점 API(apis.data.go.kr/1741000/general_restaurants/info) 실제 응답 기준이다.
 */
public final class PublicBusinessRecordMapper {

    private static final DateTimeFormatter UPDATED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TmCoordinateConverter coordinates;

    public PublicBusinessRecordMapper(TmCoordinateConverter coordinates) {
        this.coordinates = coordinates;
    }

    /** 관리번호·상호·갱신 시점이 없으면 적재할 수 없어 비운다. */
    public Optional<PublicBusinessRecord> map(Map<String, String> item) {
        String managementNo = text(item, "MNG_NO");
        String name = text(item, "BPLC_NM");
        LocalDateTime updatedAt = dateTime(text(item, "DAT_UPDT_PNT"));
        String localGovernmentCode = text(item, "OPN_ATMY_GRP_CD");
        if (managementNo == null || name == null || updatedAt == null || localGovernmentCode == null) {
            return Optional.empty();
        }
        Optional<LatLng> latLng = coordinates.toWgs84(item.get("CRD_INFO_X"), item.get("CRD_INFO_Y"));
        String statusCode = text(item, "SALS_STTS_CD");
        return Optional.of(new PublicBusinessRecord(
                managementNo,
                localGovernmentCode,
                name,
                text(item, "ROAD_NM_ADDR"),
                text(item, "LOTNO_ADDR"),
                BusinessLicenseStatus.fromSourceName(text(item, "SALS_STTS_NM")),
                statusCode == null ? "" : statusCode,
                date(text(item, "CLSBIZ_YMD")),
                latLng.map(LatLng::latitude).orElse(null),
                latLng.map(LatLng::longitude).orElse(null),
                updatedAt));
    }

    private static String text(Map<String, String> item, String field) {
        String value = item.get(field);
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static LocalDateTime dateTime(String value) {
        try {
            return value == null ? null : LocalDateTime.parse(value, UPDATED_AT);
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }

    private static LocalDate date(String value) {
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException invalid) {
            return null;
        }
    }
}
