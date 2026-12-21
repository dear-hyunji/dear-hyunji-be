package com.dearhyunji.planner.settlement.repository;

import java.time.LocalDate;

import com.dearhyunji.planner.subscription.domain.PlanType;

/** JPQL 생성자 표현식이 sum() 결과를 Long으로 넘기므로 숫자는 래퍼 타입으로 받는다. */
public record SettlementDayRow(
        LocalDate date,
        PlanType planAtUnlock,
        Integer feeRateBps,
        Long unlocks,
        Long revenueWon,
        Long feeWon,
        Long payoutWon
) {
}
