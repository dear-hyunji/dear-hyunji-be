package com.dearhyunji.planner.library.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.service.PlaceLibrarySnapshot;

@Schema(description = "플래너 장소함 장소")
public record LibraryPlaceResponse(
        @Schema(description = "장소함 장소 ID", example = "42") String id,
        @Schema(description = "카카오 장소 ID", example = "123456789") String kakaoId,
        @Schema(example = "안목 바다 카페") String name,
        @Schema(description = "목록 표시용 시·군·구와 동·읍·면 (지번 주소에서 시·도와 번지 제외)", example = "강릉시 견소동")
        String area,
        @Schema(example = "카페", allowableValues = {"식당", "카페", "숙소", "볼거리", "즐길거리", "쇼핑"}) String category,
        @Schema(description = "플래너 내부 메모", example = "2층 창가, 평일 오전이 조용함") String memo,
        @ArraySchema(arraySchema = @Schema(description = "정기 휴무 요일(월→일 순)"),
                schema = @Schema(implementation = ClosedDay.class))
        List<ClosedDay> closedDays,
        @ArraySchema(arraySchema = @Schema(description = "요일별 영업 시간(월→일 순). 없는 요일은 모름"),
                schema = @Schema(implementation = OpeningHoursValue.class))
        List<OpeningHoursValue> openingHours,
        @Schema(description = "영업 상태") LibraryPlaceStatus status,
        @Schema(description = "공공데이터 검증 상태") PlaceVerificationStatus verificationStatus,
        @Schema(description = "정기 휴무 정보 출처. UNCONFIRMED이면 운영 정보 미확인") ClosedDaysSource closedDaysSource,
        @Schema(description = "공공데이터로 영업 상태를 마지막으로 확인한 시각", nullable = true,
                example = "2026-12-07T10:15:30+09:00")
        OffsetDateTime publicDataCheckedAt,
        @Schema(description = "플래너가 운영 정보를 마지막으로 확인한 시각. 미확인이면 null", nullable = true,
                example = "2026-12-07T10:15:30+09:00")
        OffsetDateTime closedDaysCheckedAt,
        @Schema(description = "카카오맵 장소 페이지 URL", example = "https://place.map.kakao.com/123456789") String placeUrl,
        @Schema(description = "위도(WGS84, 카카오 장소 좌표)", example = "37.77186") BigDecimal latitude,
        @Schema(description = "경도(WGS84, 카카오 장소 좌표)", example = "128.94737") BigDecimal longitude,
        @Schema(description = "낙관적 잠금 버전. 수정(PATCH)·보관 해제(DELETE) 요청에 그대로 보냅니다.", example = "3")
        long version
) {
    public static LibraryPlaceResponse from(PlaceLibrarySnapshot place) {
        return new LibraryPlaceResponse(
                String.valueOf(place.id()), place.kakaoPlaceId(), place.name(), PlaceArea.from(place.addressName()),
                PlaceCategoryValue.from(place.category()), place.memo(), ClosedDayValues.sorted(place.closedDays()),
                OpeningHoursValue.sorted(place.openingHours()),
                place.status(), place.verificationStatus(), place.closedDaysSource(),
                offset(place.publicDataCheckedAt()), offset(place.closedDaysCheckedAt()), place.placeUrl(),
                place.latitude(), place.longitude(), place.version());
    }

    private static OffsetDateTime offset(LocalDateTime time) {
        return time == null ? null : time.atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime();
    }
}
