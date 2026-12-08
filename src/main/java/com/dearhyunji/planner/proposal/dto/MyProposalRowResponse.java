package com.dearhyunji.planner.proposal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyProposalRowResponse(
        String proposalId,
        String requestId,
        @Schema(description = "권역 · 시작일 ~ 종료일 (예: 강릉 · 1.03 ~ 1.04)") String title,
        @Schema(description = "예: 여성 2명 · 남성 1명") String people,
        @Schema(description = "모집 중, 마감, 여행 완료, 종료") String requestStatus,
        int unlockCount,
        @Schema(description = "EDITABLE, LOCKED_UNLOCKED, LOCKED_EXPIRED") String editState
) {
}
