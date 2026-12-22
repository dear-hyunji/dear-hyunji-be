package com.dearhyunji.guest.myplan.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyPlanVisit(
        String slotId,
        @Schema(description = "여행자가 정한 방문 시각 HH:mm. 없으면 후보의 time", nullable = true) String time
) {
}
