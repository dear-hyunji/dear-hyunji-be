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
        @Schema(description = "여행자가 바꾼 방문 시각(HH:mm). 바꾼 칸만 오고, 없으면 후보의 time을 쓴다")
        Map<String, String> times
) {
}
