package com.dearhyunji.planner.settlement.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 모든 플래너 정산이 실패 없이 끝난 날짜. */
@Entity
@Table(name = "settlement_runs")
public class SettlementRun {

    @Id
    @Column(name = "settlement_date", nullable = false)
    private LocalDate settlementDate;

    @Column(name = "completed_at", nullable = false)
    private LocalDateTime completedAt;

    protected SettlementRun() {
    }

    public static SettlementRun completed(LocalDate settlementDate, LocalDateTime now) {
        SettlementRun run = new SettlementRun();
        run.settlementDate = Objects.requireNonNull(settlementDate, "settlementDate");
        run.completedAt = Objects.requireNonNull(now, "now");
        return run;
    }

    public LocalDate settlementDate() {
        return settlementDate;
    }

    public void completeAgain(LocalDateTime now) {
        this.completedAt = Objects.requireNonNull(now, "now");
    }
}
