package com.dearhyunji.planner.subscription.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "planner_subscriptions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_planner_subscriptions_planner",
                columnNames = "planner_id"))
public class PlannerSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_type", nullable = false, length = 20)
    private PlanType planType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SubscriptionStatus status;

    @Column(name = "period_start_at", nullable = false)
    private LocalDateTime periodStartAt;

    @Column(name = "period_end_at", nullable = false)
    private LocalDateTime periodEndAt;

    @Column(name = "auto_renew", nullable = false)
    private boolean autoRenew;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected PlannerSubscription() {
    }

    private PlannerSubscription(long plannerId, LocalDateTime startAt, LocalDateTime endAt) {
        if (plannerId <= 0) {
            throw new IllegalArgumentException("plannerId must be positive");
        }
        this.plannerId = plannerId;
        this.planType = PlanType.TRIAL;
        this.status = SubscriptionStatus.TRIAL;
        this.periodStartAt = Objects.requireNonNull(startAt, "startAt");
        this.periodEndAt = Objects.requireNonNull(endAt, "endAt");
        if (!startAt.isBefore(endAt)) {
            throw new IllegalArgumentException("subscription period must increase");
        }
        this.autoRenew = false;
        this.createdAt = startAt;
        this.updatedAt = startAt;
    }

    public static PlannerSubscription startTrial(long plannerId, LocalDateTime startAt) {
        return new PlannerSubscription(plannerId, startAt, startAt.plusDays(30));
    }

    public Long getId() {
        return id;
    }

    public Long getPlannerId() {
        return plannerId;
    }

    public PlanType getPlanType() {
        return planType;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public LocalDateTime getPeriodStartAt() {
        return periodStartAt;
    }

    public LocalDateTime getPeriodEndAt() {
        return periodEndAt;
    }

    public boolean isAutoRenew() {
        return autoRenew;
    }
}
