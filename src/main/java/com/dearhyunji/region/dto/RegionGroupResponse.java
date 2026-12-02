package com.dearhyunji.region.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "상위 지역과 하위 여행권역 목록")
public record RegionGroupResponse(
        @Schema(description = "상위 지역 ID", example = "1")
        String id,
        @Schema(description = "안정적인 서비스 코드", example = "SEOUL")
        String code,
        @Schema(description = "상위 지역 이름", example = "서울")
        String name,
        @Schema(description = "선택 가능한 하위 여행권역")
        List<RegionOptionResponse> travelZones
) {
    public RegionGroupResponse {
        travelZones = List.copyOf(travelZones);
    }
}
