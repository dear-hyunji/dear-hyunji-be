package com.dearhyunji.guest.wallet.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.CursorCodec;
import com.dearhyunji.common.pagination.CursorPage;
import com.dearhyunji.common.pagination.InvalidCursorErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.Wallet;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;
import com.dearhyunji.guest.wallet.dto.LedgerItemResponse;
import com.dearhyunji.guest.wallet.dto.WalletResponse;
import com.dearhyunji.guest.wallet.repository.WalletLedgerEntryRepository;
import com.dearhyunji.guest.wallet.repository.WalletRepository;
import com.dearhyunji.guest.wallet.service.port.PaymentAmountReader;

@Service
public class WalletQueryService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    private static final String LEDGER_SCOPE = "guest-ledger";

    private final GuestProfileReader guestProfileReader;
    private final WalletRepository walletRepository;
    private final WalletLedgerEntryRepository ledgerRepository;
    private final WalletLedgerService walletLedgerService;
    private final PaymentAmountReader paymentAmountReader;
    private final CursorCodec cursorCodec;

    public WalletQueryService(GuestProfileReader guestProfileReader, WalletRepository walletRepository,
            WalletLedgerEntryRepository ledgerRepository, WalletLedgerService walletLedgerService,
            PaymentAmountReader paymentAmountReader, CursorCodec cursorCodec) {
        this.guestProfileReader = guestProfileReader;
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.walletLedgerService = walletLedgerService;
        this.paymentAmountReader = paymentAmountReader;
        this.cursorCodec = cursorCodec;
    }

    @Transactional(readOnly = true)
    public WalletResponse wallet(long accountId) {
        return WalletResponse.from(walletLedgerService.balance(guestProfileId(accountId)));
    }

    @Transactional(readOnly = true)
    public CursorPage<LedgerItemResponse> ledger(long accountId, String cursor, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        long guestProfileId = guestProfileId(accountId);
        Wallet wallet = findWallet(guestProfileId);
        String scope = LEDGER_SCOPE + ":" + guestProfileId;
        PageRequest page = PageRequest.ofSize(size + 1);

        List<WalletLedgerEntry> entries;
        if (cursor == null || cursor.isBlank()) {
            entries = ledgerRepository.findLatest(wallet.getId(), page);
        } else {
            Position position = Position.decode(cursorCodec.decode(cursor, scope, 2));
            entries = ledgerRepository.findLatestBefore(wallet.getId(), position.createdAt(), position.id(), page);
        }

        boolean hasNext = entries.size() > size;
        List<WalletLedgerEntry> rows = hasNext ? entries.subList(0, size) : entries;
        Labels labels = labels(rows);
        List<LedgerItemResponse> items = rows.stream().map(labels::toResponse).toList();
        String next = hasNext ? cursorCodec.encode(scope, Position.of(rows.getLast()).encode()) : null;
        return new CursorPage<>(items, next);
    }

    private Labels labels(List<WalletLedgerEntry> rows) {
        List<Long> paymentIds = rows.stream().map(WalletLedgerEntry::getPaymentId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, Long> paymentAmounts = paymentAmountReader.getAmountsWon(paymentIds);
        List<Long> originalIds = rows.stream().map(WalletLedgerEntry::getReversalOfId).filter(Objects::nonNull)
                .distinct().toList();
        Map<Long, LedgerKind> originalKinds = originalIds.isEmpty() ? Map.of()
                : ledgerRepository.findAllById(originalIds).stream()
                        .collect(Collectors.toMap(WalletLedgerEntry::getId, WalletLedgerEntry::getKind));
        return new Labels(paymentAmounts, originalKinds);
    }

    private long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }

    private Wallet findWallet(long guestProfileId) {
        return walletRepository.findByGuestProfileId(guestProfileId)
                .orElseThrow(() -> new ApiException(WalletErrorCode.WALLET_NOT_FOUND));
    }

    private record Labels(Map<Long, Long> paymentAmounts, Map<Long, LedgerKind> originalKinds) {

        LedgerItemResponse toResponse(WalletLedgerEntry entry) {
            return new LedgerItemResponse(
                    String.valueOf(entry.getId()),
                    entry.getCreatedAt().atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime(),
                    entry.getKind(),
                    title(entry.getKind()),
                    detail(entry),
                    entry.getPaidDelta() + entry.getBonusDelta());
        }

        private String detail(WalletLedgerEntry entry) {
            return switch (entry.getKind()) {
                case CHARGE -> {
                    Long won = paymentAmounts.get(entry.getPaymentId());
                    yield won == null ? "" : "결제 " + String.format("%,d", won) + "원";
                }
                case BONUS -> "충전 보너스";
                case REVERSAL -> {
                    LedgerKind original = originalKinds.get(entry.getReversalOfId());
                    yield original == null ? "" : title(original) + " 취소";
                }
                case UNLOCK_ALL, UNLOCK_SLOT -> "";
            };
        }

        private static String title(LedgerKind kind) {
            return switch (kind) {
                case CHARGE -> "충전";
                case BONUS -> "보너스 적립";
                case UNLOCK_ALL -> "제안서 전체 열기";
                case UNLOCK_SLOT -> "칸 열기";
                case REVERSAL -> "되돌림";
            };
        }
    }

    private record Position(LocalDateTime createdAt, long id) {

        static Position of(WalletLedgerEntry entry) {
            return new Position(entry.getCreatedAt(), entry.getId());
        }

        List<String> encode() {
            return List.of(createdAt.toString(), String.valueOf(id));
        }

        static Position decode(List<String> values) {
            try {
                return new Position(LocalDateTime.parse(values.get(0)), Long.parseLong(values.get(1)));
            } catch (DateTimeParseException | NumberFormatException e) {
                throw new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
            }
        }
    }
}
