package com.dearhyunji.planner.library.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.dearhyunji.planner.library.service.PlaceSearchSnapshot;

@Schema(description = "카카오 장소 검색 결과 페이지")
public record PlaceSearchResponse(
        @Schema(description = "서비스 카테고리로 분류 가능한 검색 결과") List<MapPlaceResponse> items,
        @Schema(description = "현재 페이지(1부터)", example = "1") int page,
        @Schema(description = "마지막 페이지 여부", example = "false") boolean isEnd
) {

    public static PlaceSearchResponse from(PlaceSearchSnapshot snapshot) {
        return new PlaceSearchResponse(
                snapshot.items().stream().map(MapPlaceResponse::from).toList(),
                snapshot.page(), snapshot.isEnd());
    }
}
