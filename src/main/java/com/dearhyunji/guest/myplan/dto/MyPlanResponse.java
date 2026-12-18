package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

public record MyPlanResponse(
        String requestId,
        String title,
        List<MyPlanDayResponse> days,
        List<MyPlanCandidateResponse> candidates,
        Map<Integer, List<String>> selected
) {
}
