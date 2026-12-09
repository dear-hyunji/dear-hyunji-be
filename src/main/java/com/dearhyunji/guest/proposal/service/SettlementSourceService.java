package com.dearhyunji.guest.proposal.service;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.CursorCodec;
import com.dearhyunji.common.pagination.InvalidCursorErrorCode;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.SettlementEntryType;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceEntry;
import com.dearhyunji.guest.proposal.service.port.SettlementSourcePage;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceReader;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;

@Service
public class SettlementSourceService implements SettlementSourceReader {

    private static final String SCOPE = "settlement-source";
    private static final long WON_PER_STAMP = 100;

    private final UnlockRepository unlockRepository;
    private final CursorCodec cursorCodec;

    public SettlementSourceService(UnlockRepository unlockRepository, CursorCodec cursorCodec) {
        this.unlockRepository = unlockRepository;
        this.cursorCodec = cursorCodec;
    }

    @Override
    @Transactional(readOnly = true)
    public SettlementSourcePage getSettlementSourceEntries(long plannerId, LocalDate settlementDate, String cursor,
            int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        String scope = SCOPE + ":" + plannerId + ":" + settlementDate;
        long afterId = cursor == null || cursor.isBlank() ? 0 : decode(cursor, scope);

        List<Object[]> rows = unlockRepository.findSettlementSources(plannerId, settlementDate.atStartOfDay(),
                settlementDate.plusDays(1).atStartOfDay(), afterId, PageRequest.ofSize(size + 1));
        boolean hasNext = rows.size() > size;
        List<SettlementSourceEntry> items = (hasNext ? rows.subList(0, size) : rows).stream()
                .map(row -> toEntry((WalletLedgerEntry) row[0], (Unlock) row[1]))
                .toList();
        String next = hasNext
                ? cursorCodec.encode(scope, List.of(String.valueOf(items.getLast().sourceEntryId())))
                : null;
        return new SettlementSourcePage(items, next);
    }

    private SettlementSourceEntry toEntry(WalletLedgerEntry entry, Unlock unlock) {
        long paidSpent = -entry.getPaidDelta();
        long bonusSpent = -entry.getBonusDelta();
        boolean reversal = entry.getKind() == LedgerKind.REVERSAL;
        return new SettlementSourceEntry(
                entry.getId(),
                unlock.getId(),
                entry.getCreatedAt(),
                paidSpent,
                bonusSpent,
                (paidSpent + bonusSpent) * WON_PER_STAMP,
                unlock.getPlanAtUnlock(),
                unlock.getFeeRateBps(),
                reversal ? SettlementEntryType.REVERSAL : SettlementEntryType.UNLOCK,
                reversal ? entry.getReversalOfId() : null);
    }

    private long decode(String cursor, String scope) {
        try {
            return Long.parseLong(cursor.isBlank() ? "0" : cursorCodec.decode(cursor, scope, 1).getFirst());
        } catch (NumberFormatException e) {
            throw new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
        }
    }
}
