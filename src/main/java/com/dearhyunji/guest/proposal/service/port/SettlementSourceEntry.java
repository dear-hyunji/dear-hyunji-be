package com.dearhyunji.guest.proposal.service.port;

import java.time.LocalDateTime;

import com.dearhyunji.planner.subscription.domain.PlanType;

public record SettlementSourceEntry(
        long sourceEntryId,
        long unlockId,
        LocalDateTime occurredAt,
        long paidSpent,
        long bonusSpent,
        long grossRevenueWon,
        PlanType planAtUnlock,
        int feeRateBps,
        SettlementEntryType entryType,
        Long reversalOfSourceEntryId) {
}
