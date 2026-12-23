package com.dearhyunji.guest.myplan.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyPlanOrderResponse(
        @Schema(description = "새 방문 순서(칸 ID)") List<String> order,
        @Schema(description = "왜 이 순서인지 AI가 쓴 설명. AI를 못 쓰면 대신 정렬했다는 안내") String reason,
        @Schema(description = "보낸 순서의 동선") Route before,
        @Schema(description = "새 순서의 동선") Route after,
        @Schema(description = "새 순서의 짧은 의도 배지. 예: 가까운 곳끼리, 숙소는 마지막") List<String> intents,
        @Schema(description = "이번 요청 뒤 남은 무료 횟수") int freeLeft,
        @Schema(description = "이번에 쓴 도장 수(무료·AI를 못 쓴 정렬·같은 입력 다시 보내기는 0)") int spent
) {

    /** AI 답(순서·이유)만 있고 동선·횟수는 아직 안 채운 응답. */
    public static MyPlanOrderResponse of(List<String> order, String reason) {
        return new MyPlanOrderResponse(order, reason, null, null, List.of(), 0, 0);
    }

    public MyPlanOrderResponse withRoute(Route before, Route after, List<String> intents) {
        return new MyPlanOrderResponse(order, reason, before, after, intents, freeLeft, spent);
    }

    public MyPlanOrderResponse withUsage(int freeLeft, int spent) {
        return new MyPlanOrderResponse(order, reason, before, after, intents, freeLeft, spent);
    }

    public record Route(
            @Schema(description = "칸 사이 추정 거리 합(m). 제안서 legs와 같은 기준(직선거리 × 1.3)") long distanceM,
            @Schema(description = "칸 사이 추정 이동 시간 합(분). 제안서 legs와 같은 기준, 의뢰서에서 뺀 이동수단 반영") int minutes,
            @Schema(description = "동선 특징 배지. 예: 되돌아가는 길, 긴 이동 있음, 모두 걸어서") List<String> badges
    ) {
    }
}
