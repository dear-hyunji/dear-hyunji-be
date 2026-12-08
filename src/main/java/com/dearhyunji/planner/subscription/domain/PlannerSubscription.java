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

    public static final int TRIAL_DAYS = 30;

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

    private PlannerSubscription(long plannerId,
            PlanType planType,
            SubscriptionStatus status,
            LocalDateTime startAt,
            LocalDateTime endAt,
            boolean autoRenew) {
        if (plannerId <= 0) {
            throw new IllegalArgumentException("plannerId must be positive");
        }
        this.plannerId = plannerId;
        this.planType = planType;
        this.status = status;
        this.periodStartAt = Objects.requireNonNull(startAt, "startAt");
        this.periodEndAt = Objects.requireNonNull(endAt, "endAt");
        if (!startAt.isBefore(endAt)) {
            throw new IllegalArgumentException("subscription period must increase");
        }
        this.autoRenew = autoRenew;
        this.createdAt = startAt;
        this.updatedAt = startAt;
    }

    public static PlannerSubscription startTrial(long plannerId, LocalDateTime startAt) {
        return new PlannerSubscription(plannerId, PlanType.TRIAL, SubscriptionStatus.TRIAL,
                startAt, startAt.plusDays(TRIAL_DAYS), false);
    }

    /** 구독 행이 없던 플래너가 프리미엄을 결제한다. 자동 갱신은 켜진 상태로 시작한다. */
    public static PlannerSubscription startPremium(long plannerId, LocalDateTime paidAt) {
        return new PlannerSubscription(plannerId, PlanType.PREMIUM, SubscriptionStatus.ACTIVE,
                paidAt, premiumPeriodEnd(paidAt), true);
    }

    /**
     * 배치를 기다리지 않고 지금 시각 기준으로 체험·구독이 유효한지 본다.
     * 종료 시각은 exclusive라 periodEndAt과 같은 시각이면 이미 끝난 것이다.
     */
    public boolean isCurrent(LocalDateTime now) {
        return status != SubscriptionStatus.EXPIRED && now.isBefore(periodEndAt);
    }

    /** 화면·수수료에 쓰는 지금의 요금제. 끝난 체험·구독은 배치 전이라도 BASIC이다. */
    public PlanType effectivePlan(LocalDateTime now) {
        return isCurrent(now) ? planType : PlanType.BASIC;
    }

    public boolean isPremiumInProgress(LocalDateTime now) {
        return isCurrent(now) && planType == PlanType.PREMIUM;
    }

    /** 체험 중이거나 끝난 행을 프리미엄 결제 시각부터 새 기간으로 바꾼다. 남은 체험 기간은 이어 붙이지 않는다. */
    public void upgradeToPremium(LocalDateTime paidAt) {
        if (isPremiumInProgress(paidAt)) {
            throw new IllegalStateException("premium is already in progress");
        }
        this.planType = PlanType.PREMIUM;
        this.status = SubscriptionStatus.ACTIVE;
        this.periodStartAt = paidAt;
        this.periodEndAt = premiumPeriodEnd(paidAt);
        this.autoRenew = true;
        this.updatedAt = paidAt;
    }

    /**
     * 체험은 종료 후 프리미엄 자동 전환 여부만 바꾼다.
     * 프리미엄은 끄면 CANCELED(기간 끝까지 유지), 다시 켜면 ACTIVE로 돌아온다.
     */
    public void changeAutoRenew(boolean on, LocalDateTime now) {
        if (!isCurrent(now)) {
            throw new IllegalStateException("subscription is not in progress");
        }
        if (planType == PlanType.PREMIUM) {
            this.status = on ? SubscriptionStatus.ACTIVE : SubscriptionStatus.CANCELED;
        }
        this.autoRenew = on;
        this.updatedAt = now;
    }

    /**
     * 끝난 기간을 정리한다. 자동 갱신이면 이전 종료 시각을 다음 결제 시각으로 보고 기간을 잇고,
     * 서버가 멈춰 여러 기간이 밀렸으면 현재 시각을 넘을 때까지 반복한다. 변경이 있으면 true.
     */
    public boolean settle(LocalDateTime now) {
        boolean changed = false;
        while (status != SubscriptionStatus.EXPIRED && !now.isBefore(periodEndAt)) {
            if (autoRenew && status != SubscriptionStatus.CANCELED) {
                this.planType = PlanType.PREMIUM;
                this.status = SubscriptionStatus.ACTIVE;
                this.periodStartAt = periodEndAt;
                this.periodEndAt = premiumPeriodEnd(periodStartAt);
            } else {
                this.status = SubscriptionStatus.EXPIRED;
                this.autoRenew = false;
            }
            changed = true;
        }
        if (changed) {
            this.updatedAt = now;
        }
        return changed;
    }

    /** 결제 시각에서 다음 달 같은 날짜·시각. 그 날짜가 없으면 말일로 보정한다(plusMonths 규칙). */
    static LocalDateTime premiumPeriodEnd(LocalDateTime paidAt) {
        return paidAt.plusMonths(1);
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
