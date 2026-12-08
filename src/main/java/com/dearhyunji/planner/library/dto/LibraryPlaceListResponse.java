package com.dearhyunji.planner.library.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "활성 장소함 목록과 용량")
public record LibraryPlaceListResponse(
        @Schema(description = "필터에 맞는 활성 장소(최신 등록순)") List<LibraryPlaceResponse> items,
        @Schema(description = "필터와 무관한 활성 장소 전체 개수", example = "12") long totalCount,
        @Schema(description = "활성 장소 최대 보관 수", example = "300") int capacity
) {
}
