package com.dearhyunji.guest.myplan.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

public record MyPlanOrderResponse(
        @Schema(description = "새 방문 순서(칸 ID)") List<String> order,
        @Schema(description = "왜 이 순서인지 AI가 쓴 설명. AI를 못 쓰면 대신 정렬했다는 안내") String reason
) {
}
