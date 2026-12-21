package com.dearhyunji.planner.profile.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "플래너 최초 온보딩 요청")
public record PlannerOnboardingRequest(
        @Schema(description = "활동할 여행권역 ID", example = "101") String regionId,
        @Schema(description = "온보딩과 함께 30일 무료체험을 시작할지 여부", example = "true") Boolean startTrial
) {
}
