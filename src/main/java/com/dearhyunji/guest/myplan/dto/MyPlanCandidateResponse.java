package com.dearhyunji.guest.myplan.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyPlanCandidateResponse(
        String slotId,
        String proposalId,
        int day,
        String time,
        String category,
        @Schema(description = "제안서 권역 이름 + \" 현지\". 예: 강릉 현지") String plannerLabel,
        @Schema(description = "열어 본 칸과 공개 칸만 이름이 온다", nullable = true) String name,
        @Schema(description = "아직 안 연 가린 칸의 힌트", nullable = true) String hint,
        boolean selectable,
        @Schema(description = "카카오 장소 ID. 같은 장소를 여러 현지가 추천했는지 셀 때 쓴다. 열어 본 칸과 공개 칸만", nullable = true)
        String placeKey,
        @Schema(description = "현지가 칸에 적은 한 줄 설명. 열어 본 칸과 공개 칸만", nullable = true) String note
) {
}
