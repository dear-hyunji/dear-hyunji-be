package com.dearhyunji.guest.wallet.dto;

import java.time.OffsetDateTime;

import com.dearhyunji.guest.wallet.domain.LedgerKind;

public record LedgerItemResponse(
        String id,
        OffsetDateTime at,
        LedgerKind kind,
        String title,
        String detail,
        long amount,
        String proposalId,
        String tripRequestId) {
}
