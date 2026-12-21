package com.dearhyunji.planner.proposal.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 RouteResult. legs[i]는 그 Day의 i번째 칸에서 i+1번째 칸으로 가는 이동이다. */
public record RouteResultResponse(
        int day,
        @Schema(description = "칸 사이 이동. 예) 도보 10분 · 700m, 자차 15분 · 6.2km") List<String> legs,
        @Schema(description = "계산 기준 안내") String note
) {

    public RouteResultResponse {
        legs = List.copyOf(legs);
    }
}
