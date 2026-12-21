package com.dearhyunji.planner.proposal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 AiPick. */
public record AiPickResponse(
        @Schema(description = "장소함 장소 ID") String placeId,
        @Schema(description = "장소 이름(장소함 값)") String name,
        @Schema(description = "추천 이유(플래너에게만 보임)") String reason,
        @Schema(description = "운영 정보 미확인이거나 확인한 지 30일이 지나 '확인 필요'. 이대로 넣으면 제출 검증에서 위반이다")
        boolean needsCheck,
        @Schema(description = "의뢰서 여행권역 밖 장소(주소의 시·군·구 기준). 주소로 판단할 수 없으면 false")
        boolean outsideRegion
) {
}
