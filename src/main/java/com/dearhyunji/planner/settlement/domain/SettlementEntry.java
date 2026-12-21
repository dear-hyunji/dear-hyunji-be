package com.dearhyunji.planner.settlement.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.dearhyunji.guest.proposal.service.port.SettlementEntryType;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceEntry;
import com.dearhyunji.planner.subscription.domain.PlanType;

/** 정산 원천 한 건을 정산한 결과. 만든 뒤에는 바꾸지 않는다(되돌림은 음수 행이 새로 들어온다). */
@Entity
@Table(name = "settlement_entries")
public class SettlementEntry {

    public static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyy-MM");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planner_id", nullable = false)
    private long plannerId;

    @Column(name = "source_entry_id", nullable = false, unique = true)
    private long sourceEntryId;

    @Column(name = "unlock_id", nullable = false)
    private long unlockId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, length = 20)
    private SettlementEntryType entryType;

    @Column(name = "reversal_of_source_entry_id")
    private Long reversalOfSourceEntryId;

    @Column(name = "settlement_date", nullable = false)
    private LocalDate settlementDate;

    @Column(name = "settlement_month", nullable = false, length = 7)
    private String settlementMonth;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "paid_spent", nullable = false)
    private long paidSpent;

    @Column(name = "bonus_spent", nullable = false)
    private long bonusSpent;

    @Column(name = "gross_revenue_won", nullable = false)
    private long grossRevenueWon;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_at_unlock", nullable = false, length = 20)
    private PlanType planAtUnlock;

    @Column(name = "fee_rate_bps", nullable = false)
    private int feeRateBps;

    @Column(name = "fee_won", nullable = false)
    private long feeWon;

    @Column(name = "payout_won", nullable = false)
    private long payoutWon;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected SettlementEntry() {
    }

    public static SettlementEntry settle(long plannerId, LocalDate settlementDate, SettlementSourceEntry source,
            LocalDateTime now) {
        SettlementEntry entry = new SettlementEntry();
        entry.plannerId = plannerId;
        entry.sourceEntryId = source.sourceEntryId();
        entry.unlockId = source.unlockId();
        entry.entryType = Objects.requireNonNull(source.entryType(), "entryType");
        entry.reversalOfSourceEntryId = source.reversalOfSourceEntryId();
        entry.settlementDate = Objects.requireNonNull(settlementDate, "settlementDate");
        entry.settlementMonth = settlementDate.format(MONTH);
        entry.occurredAt = Objects.requireNonNull(source.occurredAt(), "occurredAt");
        entry.paidSpent = source.paidSpent();
        entry.bonusSpent = source.bonusSpent();
        entry.grossRevenueWon = source.grossRevenueWon();
        entry.planAtUnlock = Objects.requireNonNull(source.planAtUnlock(), "planAtUnlock");
        entry.feeRateBps = source.feeRateBps();
        entry.feeWon = SettlementFee.feeWon(source.grossRevenueWon(), source.feeRateBps());
        entry.payoutWon = source.grossRevenueWon() - entry.feeWon;
        entry.createdAt = Objects.requireNonNull(now, "now");
        return entry;
    }

    public long getSourceEntryId() {
        return sourceEntryId;
    }

    public long getGrossRevenueWon() {
        return grossRevenueWon;
    }

    public long getFeeWon() {
        return feeWon;
    }

    public long getPayoutWon() {
        return payoutWon;
    }
}
