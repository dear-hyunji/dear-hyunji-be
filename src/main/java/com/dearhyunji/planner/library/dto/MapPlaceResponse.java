package com.dearhyunji.planner.library.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

import com.dearhyunji.planner.library.service.PlaceSearchSnapshot;

@Schema(description = "카카오 장소 검색 결과")
public record MapPlaceResponse(
        @Schema(description = "카카오 장소 ID", example = "123456789") String kakaoId,
        @Schema(example = "안목 바다 카페") String name,
        @Schema(description = "목록 표시용 시·군·구와 동·읍·면 (지번 주소에서 시·도와 번지 제외)", example = "강릉시 견소동")
        String area,
        @Schema(description = "카카오 카테고리 원문", example = "음식점 > 카페") String kind,
        @Schema(example = "카페", allowableValues = {"식당", "카페", "숙소", "볼거리", "즐길거리", "쇼핑"}) String category,
        @Schema(description = "지번 주소", example = "강원 강릉시 견소동 1") String addressName,
        @Schema(description = "도로명 주소", nullable = true, example = "강원 강릉시 창해로14번길 20") String roadAddressName,
        @Schema(nullable = true, example = "033-000-0000") String phone,
        @Schema(example = "37.77186") BigDecimal latitude,
        @Schema(example = "128.94737") BigDecimal longitude,
        @Schema(description = "카카오맵 장소 페이지 URL. 운영 정보 확인 링크로 사용합니다.",
                example = "https://place.map.kakao.com/123456789") String placeUrl,
        @Schema(description = "백엔드가 확인한 검색 결과임을 증명하는 10분 유효 opaque 서명 토큰. 장소함 등록에 그대로 전달합니다.")
        String placeToken
) {
    public static MapPlaceResponse from(PlaceSearchSnapshot.Item item) {
        var place = item.place();
        return new MapPlaceResponse(
                place.kakaoPlaceId(), place.name(), PlaceArea.from(place.addressName()), place.kakaoCategoryName(),
                PlaceCategoryValue.from(place.category()), place.addressName(), place.roadAddressName(), place.phone(),
                place.latitude(), place.longitude(), place.placeUrl(), item.placeToken());
    }
}
