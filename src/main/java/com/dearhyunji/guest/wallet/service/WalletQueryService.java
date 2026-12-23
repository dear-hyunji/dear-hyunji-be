package com.dearhyunji.guest.wallet.service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
import com.dearhyunji.guest.wallet.dto.LedgerItemResponse;
import com.dearhyunji.guest.wallet.dto.WalletResponse;
import com.dearhyunji.guest.wallet.repository.LedgerRow;
import com.dearhyunji.guest.wallet.repository.WalletLedgerQueryMapper;
import com.dearhyunji.guest.wallet.repository.WalletRepository;
import com.dearhyunji.guest.wallet.service.port.PaymentAmountReader;

@Service
public class WalletQueryService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    private static final String LEDGER_SCOPE = "guest-ledger";
    private static final DateTimeFormatter TRIP_DATE = DateTimeFormatter.ofPattern("M/d");

    private final GuestProfileReader guestProfileReader;
    private final WalletRepository walletRepository;
    private final WalletLedgerQueryMapper ledgerQueryMapper;
    private final WalletLedgerService walletLedgerService;
    private final PaymentAmountReader paymentAmountReader;
    private final CursorCodec cursorCodec;

    public WalletQueryService(GuestProfileReader guestProfileReader, WalletRepository walletRepository,
            WalletLedgerQueryMapper ledgerQueryMapper, WalletLedgerService walletLedgerService,
            PaymentAmountReader paymentAmountReader, CursorCodec cursorCodec) {
        this.guestProfileReader = guestProfileReader;
        this.walletRepository = walletRepository;
        this.ledgerQueryMapper = ledgerQueryMapper;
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
        Position position = cursor == null || cursor.isBlank() ? null
                : Position.decode(cursorCodec.decode(cursor, scope, 2));

        List<LedgerRow> page = ledgerQueryMapper.findPage(wallet.getId(),
                position == null ? null : position.createdAt(), position == null ? null : position.id(), size + 1);
        boolean hasNext = page.size() > size;
        List<LedgerRow> rows = hasNext ? page.subList(0, size) : page;
        List<Long> paymentIds = rows.stream().map(LedgerRow::paymentId).filter(Objects::nonNull).distinct().toList();
        Map<Long, Long> paymentAmounts = paymentAmountReader.getAmountsWon(paymentIds);
        List<LedgerItemResponse> items = rows.stream().map(row -> toResponse(row, paymentAmounts)).toList();
        String next = hasNext ? cursorCodec.encode(scope, Position.of(rows.getLast()).encode()) : null;
        return new CursorPage<>(items, next);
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

    private static LedgerItemResponse toResponse(LedgerRow row, Map<Long, Long> paymentAmounts) {
        return new LedgerItemResponse(
                String.valueOf(row.id()),
                row.createdAt().atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime(),
                row.kind(),
                title(row.kind()),
                detail(row, paymentAmounts),
                row.paidDelta() + row.bonusDelta(),
                row.proposalId() == null ? null : String.valueOf(row.proposalId()),
                row.tripRequestId() == null ? null : String.valueOf(row.tripRequestId()));
    }

    private static String detail(LedgerRow row, Map<Long, Long> paymentAmounts) {
        return switch (row.kind()) {
            case CHARGE -> {
                Long won = row.paymentId() == null ? null : paymentAmounts.get(row.paymentId());
                yield won == null ? "" : "결제 " + String.format("%,d", won) + "원";
            }
            case BONUS -> "충전 보너스";
            case REVERSAL -> joined(row.originalKind() == null ? "" : title(row.originalKind()) + " 취소",
                    trip(row));
            case UNLOCK_ALL, UNLOCK_SLOT -> trip(row);
            case ROUTE_OPTIMIZE -> "내 일정";
        };
    }

    private static String trip(LedgerRow row) {
        if (row.tripStartDate() == null || row.tripEndDate() == null) {
            return "";
        }
        String start = TRIP_DATE.format(row.tripStartDate());
        if (row.tripStartDate().equals(row.tripEndDate())) {
            return start + " 여행";
        }
        return start + "~" + TRIP_DATE.format(row.tripEndDate()) + " 여행";
    }

    private static String joined(String first, String second) {
        if (first.isEmpty()) {
            return second;
        }
        return second.isEmpty() ? first : first + " · " + second;
    }

    private static String title(LedgerKind kind) {
        return switch (kind) {
            case CHARGE -> "충전";
            case BONUS -> "보너스 적립";
            case UNLOCK_ALL -> "제안서 전체 열기";
            case UNLOCK_SLOT -> "칸 열기";
            case ROUTE_OPTIMIZE -> "동선 최적화";
            case REVERSAL -> "되돌림";
        };
    }

    private record Position(LocalDateTime createdAt, long id) {

        static Position of(LedgerRow row) {
            return new Position(row.createdAt(), row.id());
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
