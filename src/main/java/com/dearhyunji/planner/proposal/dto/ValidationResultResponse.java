package com.dearhyunji.planner.proposal.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 ValidationResult와 같은 모양. 제출 버튼은 canSubmit으로, 칸 배지는 items로 그린다. */
public record ValidationResultResponse(
        @Schema(description = "칸마다 하나씩, 작업본 순서대로") List<ItemValidation> items,
        @Schema(description = "검증 단계별 요약") List<Step> steps,
        @Schema(description = "problems가 비어 있으면 true") boolean canSubmit,
        @Schema(description = "제출을 막는 문제. 제출 422의 message는 이 중 첫 번째") List<String> problems
) {

    public record ItemValidation(
            @Schema(description = "칸 ID") String itemId,
            @Schema(description = "PASS, CHECK, VIOLATION") String kind,
            @Schema(description = "PUBLIC_DATA, AI, RULE") String source,
            String message,
            @Schema(description = "플래너 대응(response) 입력이 필요한지. AI 의미 검증 전까지 항상 false") boolean needsResponse
    ) {
    }

    public record Step(String label, String result, @Schema(description = "PASS, CHECK, VIOLATION") String kind) {
    }
}
