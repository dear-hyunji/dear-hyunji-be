package com.dearhyunji.planner.proposal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 AiPick. */
public record AiPickResponse(
        @Schema(description = "장소함 장소 ID") String placeId,
        @Schema(description = "장소 이름(장소함 값)") String name,
        @Schema(description = "추천 이유(플래너에게만 보임)") String reason
) {
}
