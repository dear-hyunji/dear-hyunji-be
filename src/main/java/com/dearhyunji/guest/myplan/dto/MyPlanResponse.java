package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyPlanResponse(
        String requestId,
        String title,
        List<MyPlanDayResponse> days,
        List<MyPlanCandidateResponse> candidates,
        Map<Integer, List<String>> selected,
        @Schema(description = "예전 모양. 칸별 첫 방문의 바꾼 시각(HH:mm). 같은 칸 여러 번은 visits를 본다")
        Map<String, String> times,
        @Schema(description = "날짜별 방문 목록(순서 = 방문 순서). 같은 칸이 하루 3번까지 올 수 있다")
        Map<Integer, List<MyPlanVisit>> visits,
        @Schema(description = "이 일정에서 남은 무료 동선 최적화 횟수(일정당 3번, 그 뒤로는 1번에 1도장)") int optimizeFreeLeft
) {
}
