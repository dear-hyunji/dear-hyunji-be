package com.dearhyunji.region.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "선택 가능한 여행권역")
public record RegionOptionResponse(
        @Schema(description = "여행권역 ID", example = "14")
        String id,
        @Schema(description = "안정적인 서비스 코드", example = "SEOUL_CENTRAL_NW")
        String code,
        @Schema(description = "여행권역 이름", example = "도심·서북권 (종로·용산·마포)")
        String name
) {
}
