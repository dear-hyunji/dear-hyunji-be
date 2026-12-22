package com.dearhyunji.guest.wallet.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.dearhyunji.guest.wallet.domain.LedgerKind;

public record LedgerRow(
        long id,
        LocalDateTime createdAt,
        LedgerKind kind,
        long paidDelta,
        long bonusDelta,
        Long paymentId,
        LedgerKind originalKind,
        Long proposalId,
        Long tripRequestId,
        LocalDate tripStartDate,
        LocalDate tripEndDate
) {
}
