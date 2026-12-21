package com.dearhyunji.guest.wallet.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.dearhyunji.common.exception.ApiException;

// 유빈이 지갑. GuestProfile 1 : 1.
// 유료(paid)·보너스(bonus) 잔액을 나눠 든다 → 정산·환불 때 어느 돈이 쓰였는지 구분해야 해서.
@Entity
@Table(
        name = "wallets",
        uniqueConstraints = @UniqueConstraint(name = "uk_wallets_guest_profile", columnNames = "guest_profile_id"))
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "paid_balance", nullable = false)
    private long paidBalance;

    @Column(name = "bonus_balance", nullable = false)
    private long bonusBalance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Wallet() {
    }

    private Wallet(Long guestProfileId, LocalDateTime now) {
        this.guestProfileId = guestProfileId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Wallet open(Long guestProfileId, LocalDateTime now) {
        return new Wallet(guestProfileId, now);
    }

    // 충전은 유료, 보너스는 보너스 잔액으로.
    public WalletLedgerEntry credit(LedgerKind kind, long stamps, Long paymentId, LocalDateTime now) {
        if (!kind.isCredit()) {
            throw new IllegalArgumentException("not a credit kind: " + kind);
        }
        requirePositive(stamps);
        long paidDelta = kind == LedgerKind.CHARGE ? stamps : 0;
        long bonusDelta = kind == LedgerKind.BONUS ? stamps : 0;
        return apply(kind, paidDelta, bonusDelta, paymentId, null, null, now);
    }

    public WalletLedgerEntry spend(LedgerKind kind, long stamps, Long unlockId, LocalDateTime now) {
        if (!kind.isSpend()) {
            throw new IllegalArgumentException("not a spend kind: " + kind);
        }
        requirePositive(stamps);
        if (paidBalance + bonusBalance < stamps) {
            throw new ApiException(WalletErrorCode.INSUFFICIENT_STAMPS);
        }
        // 보너스 먼저 쓰고 모자라면 유료에서. 실제 돈을 최대한 아끼는 순서.
        long bonusSpent = Math.min(bonusBalance, stamps);
        long paidSpent = stamps - bonusSpent;
        return apply(kind, -paidSpent, -bonusSpent, null, unlockId, null, now);
    }

    // 정정은 원래 기록을 고치지 않고 반대 기록을 하나 더 남긴다(append-only).
    // 같은 재원으로 되돌린다: 보너스로 쓴 건 보너스로, 유료로 쓴 건 유료로.
    public WalletLedgerEntry reverse(WalletLedgerEntry original, LocalDateTime now) {
        if (!original.getWalletId().equals(id) || !original.getKind().isSpend()) {
            throw new ApiException(WalletErrorCode.NOT_REVERSIBLE);
        }
        return apply(LedgerKind.REVERSAL, -original.getPaidDelta(), -original.getBonusDelta(),
                null, original.getUnlockId(), original.getId(), now);
    }

    // 잔액 변경은 전부 여기 한 곳에서: 잔액 바꾸기 + 원장 기록 만들기를 항상 같이.
    // 그래서 원장 합계와 잔액이 어긋날 수가 없다.
    private WalletLedgerEntry apply(LedgerKind kind, long paidDelta, long bonusDelta,
            Long paymentId, Long unlockId, Long reversalOfId, LocalDateTime now) {
        long nextPaid = paidBalance + paidDelta;
        long nextBonus = bonusBalance + bonusDelta;
        // 0 미만 금지. DB CHECK에도 같은 규칙이 있지만 여기서 먼저 막아서 402로 응답.
        if (nextPaid < 0 || nextBonus < 0) {
            throw new ApiException(WalletErrorCode.INSUFFICIENT_STAMPS);
        }
        this.paidBalance = nextPaid;
        this.bonusBalance = nextBonus;
        this.updatedAt = now;
        return WalletLedgerEntry.record(id, kind, paidDelta, bonusDelta, nextPaid, nextBonus,
                paymentId, unlockId, reversalOfId, now);
    }

    private static void requirePositive(long stamps) {
        if (stamps <= 0) {
            throw new IllegalArgumentException("stamps must be positive");
        }
    }

    public Long getId() {
        return id;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public long getPaidBalance() {
        return paidBalance;
    }

    public long getBonusBalance() {
        return bonusBalance;
    }

    public long getTotalBalance() {
        return paidBalance + bonusBalance;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
