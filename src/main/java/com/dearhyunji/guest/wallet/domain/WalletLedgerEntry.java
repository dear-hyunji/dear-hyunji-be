package com.dearhyunji.guest.wallet.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

// 도장 원장. 한 번 쓰면 UPDATE·DELETE 안 한다(@Immutable, 칼럼 전부 updatable = false).
// 잔액이 이상하면 원장만 다시 더해서 원인을 찾을 수 있어야 해서.
@Entity
@Immutable
@Table(name = "wallet_ledger_entries")
public class WalletLedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "wallet_id", nullable = false, updatable = false)
    private Long walletId;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 20)
    private LedgerKind kind;

    @Column(name = "paid_delta", nullable = false, updatable = false)
    private long paidDelta;

    @Column(name = "bonus_delta", nullable = false, updatable = false)
    private long bonusDelta;

    // 거래 직후 잔액 스냅샷. 내 지갑 내역 화면에서 줄마다 잔액을 다시 계산 안 해도 된다.
    @Column(name = "paid_balance_after", nullable = false, updatable = false)
    private long paidBalanceAfter;

    @Column(name = "bonus_balance_after", nullable = false, updatable = false)
    private long bonusBalanceAfter;

    @Column(name = "payment_id", updatable = false)
    private Long paymentId;

    @Column(name = "unlock_id", updatable = false)
    private Long unlockId;

    // 정정이면 원래 기록 ID. UNIQUE라 같은 기록을 두 번 정정 못 한다.
    @Column(name = "reversal_of_id", updatable = false)
    private Long reversalOfId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected WalletLedgerEntry() {
    }

    static WalletLedgerEntry record(Long walletId, LedgerKind kind, long paidDelta, long bonusDelta,
            long paidBalanceAfter, long bonusBalanceAfter,
            Long paymentId, Long unlockId, Long reversalOfId, LocalDateTime now) {
        WalletLedgerEntry entry = new WalletLedgerEntry();
        entry.walletId = walletId;
        entry.kind = kind;
        entry.paidDelta = paidDelta;
        entry.bonusDelta = bonusDelta;
        entry.paidBalanceAfter = paidBalanceAfter;
        entry.bonusBalanceAfter = bonusBalanceAfter;
        entry.paymentId = paymentId;
        entry.unlockId = unlockId;
        entry.reversalOfId = reversalOfId;
        entry.createdAt = now;
        return entry;
    }

    // 열람 때 유료·보너스를 각각 얼마 썼는지. 정산은 이 값을 본다.
    public long getPaidSpent() {
        return kind.isSpend() ? -paidDelta : 0;
    }

    public long getBonusSpent() {
        return kind.isSpend() ? -bonusDelta : 0;
    }

    public Long getId() {
        return id;
    }

    public Long getWalletId() {
        return walletId;
    }

    public LedgerKind getKind() {
        return kind;
    }

    public long getPaidDelta() {
        return paidDelta;
    }

    public long getBonusDelta() {
        return bonusDelta;
    }

    public long getPaidBalanceAfter() {
        return paidBalanceAfter;
    }

    public long getBonusBalanceAfter() {
        return bonusBalanceAfter;
    }

    public Long getPaymentId() {
        return paymentId;
    }

    public Long getUnlockId() {
        return unlockId;
    }

    public Long getReversalOfId() {
        return reversalOfId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
