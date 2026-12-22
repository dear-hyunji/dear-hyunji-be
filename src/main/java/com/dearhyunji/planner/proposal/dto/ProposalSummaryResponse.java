package com.dearhyunji.planner.proposal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 ProposalSummary와 같은 모양. 여행자가 받은 제안서 목록의 카드 하나. */
public record ProposalSummaryResponse(
        String id,
        @Schema(description = "제안서 권역 이름 + \" 현지\". 예: 강릉 현지") String plannerLabel,
        @Schema(description = "체험·프리미엄 구독 중인 현지") boolean premium,
        @Schema(description = "현지력. 후기가 없으면 50") int localScore,
        @Schema(description = "현지력에 반영된 후기 수") long ratingCount,
        @Schema(description = "칸 수") long placeCount,
        @Schema(description = "가린 칸 수") long blindSlotCount,
        @Schema(description = "제출 때 검증 통과한 칸 수") long passCount,
        @Schema(description = "제출 때 확인 필요였던 칸 수") long checkCount,
        @Schema(description = "지금 전체 열기를 누르면 낼 도장. 모두 열었으면 0") int fullPriceNow,
        @Schema(description = "상세를 연 적도, 도장으로 연 적도 없음") boolean unread,
        @Schema(description = "의뢰서 맞춤 정도 10점 구간(0~10). fitScore를 쓰는 화면으로 바뀌면 뺀다") int fitGrade,
        @Schema(description = "요청 반영도 0~100(1점 단위). 이유는 가린 칸 내용이 샐 수 있어 내려 주지 않음") int fitScore
) {
}
