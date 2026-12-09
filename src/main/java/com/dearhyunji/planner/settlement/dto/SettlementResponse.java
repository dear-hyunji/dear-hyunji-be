package com.dearhyunji.planner.settlement.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 Settlement와 같은 모양. 금액은 원 단위 정수. */
public record SettlementResponse(
        @Schema(description = "조회한 달 YYYY-MM") String month,
        @Schema(description = "정산 내역이 있는 달, 최근 순. 내역이 없으면 이번 달만") List<String> months,
        long revenueWon,
        long feeWon,
        long payoutWon,
        @Schema(description = "날짜·요금제별 줄, 최근 날짜부터") List<Row> rows
) {

    public record Row(
            @Schema(description = "YYYY-MM-DD") String date,
            @Schema(description = "열람 수. 되돌린 열람은 뺀다") long unlocks,
            long revenueWon,
            @Schema(description = "열람 시점 수수료율(%). 0.01% 단위까지, 예 50 또는 12.5") double feeRatePercent,
            @Schema(description = "열람 시점 요금제") String planAtUnlock,
            long feeWon,
            long payoutWon,
            @Schema(description = "지급 완료 여부. 지급 기능 전까지 항상 false") boolean paid
    ) {
    }
}
