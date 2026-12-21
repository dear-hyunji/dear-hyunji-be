package com.dearhyunji.guest.wallet.repository;

import java.time.LocalDateTime;

import com.dearhyunji.guest.wallet.domain.LedgerKind;

public record LedgerRow(
        long id,
        LocalDateTime createdAt,
        LedgerKind kind,
        long paidDelta,
        long bonusDelta,
        Long paymentId,
        LedgerKind originalKind
) {
}
