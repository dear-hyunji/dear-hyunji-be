package com.dearhyunji.planner.proposal.dto;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 ValidationResult와 같은 모양. 제출 버튼은 canSubmit으로, 칸 배지는 items로 그린다. */
public record ValidationResultResponse(
        @Schema(description = "칸마다 하나씩, 작업본 순서대로") List<ItemValidation> items,
        @Schema(description = "검증 단계별 요약") List<Step> steps,
        @Schema(description = "규칙 위반과 미해결 AI 충돌 등 problems가 비어 있으면 true. AI 확인 실패만으로는 false가 되지 않음") boolean canSubmit,
        @Schema(description = "제출을 막는 문제. 제출 422의 message는 이 중 첫 번째") List<String> problems
) {

    public record ItemValidation(
            @Schema(description = "칸 ID") String itemId,
            @Schema(description = "PASS, CHECK, VIOLATION") String kind,
            @Schema(description = "PUBLIC_DATA, AI, RULE") String source,
            String message,
            @Schema(description = "미해결 충돌(이전 검증에서 발견하고 해결 확인 전인 충돌 포함)이면 true. CHECK·AI여도 단순 미검증 안내는 false") boolean needsResponse
    ) {
    }

    public record Step(String label, String result, @Schema(description = "PASS, CHECK, VIOLATION") String kind,
            @Schema(description = "미검증 이유: RATE_LIMITED, CHECK_FAILED, NOT_CHECKED. 그 외 null") String unavailableReason,
            @Schema(description = "시간당 한도 초과 시 가장 이른 재시도 시점(ISO-8601 UTC). 그 외 null") Instant retryAt) {
        public Step(String label, String result, String kind) {
            this(label, result, kind, null, null);
        }
    }
}
