package com.dearhyunji.region.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "선택 가능한 여행권역")
public record RegionOptionResponse(
        @Schema(description = "여행권역 ID", example = "14")
        String id,
        @Schema(description = "안정적인 서비스 코드", example = "SEOUL_CENTRAL_NW")
        String code,
        @Schema(description = "여행권역 이름", example = "도심·서북권 (종로·용산·마포)")
        String name,
        @Schema(description = "이 권역에 들어가는 시·군·구. 시·도 전체면 \"부산 전역\"처럼 한 줄",
                example = "[\"종로구\", \"중구\", \"용산구\", \"은평구\", \"서대문구\", \"마포구\"]")
        List<String> districts
) {

    public RegionOptionResponse {
        districts = List.copyOf(districts);
    }
}
