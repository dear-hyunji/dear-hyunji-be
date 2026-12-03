package com.dearhyunji.planner.profile.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "플래너 활동 여행권역 변경 요청")
public record PlannerRegionChangeRequest(
        @Schema(description = "새로 활동할 여행권역 ID", example = "205") String regionId
) {
}
