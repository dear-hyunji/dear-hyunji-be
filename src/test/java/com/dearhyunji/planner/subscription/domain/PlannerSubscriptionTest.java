package com.dearhyunji.planner.subscription.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class PlannerSubscriptionTest {

    private static final LocalDateTime JAN_31 = LocalDateTime.of(2026, 1, 31, 10, 30);

    @Test
    void trialEndsExactlyThirtyDaysAfterItStarts() {
        PlannerSubscription subscription = PlannerSubscription.startTrial(1L, JAN_31);

        assertThat(subscription.getPlanType()).isEqualTo(PlanType.TRIAL);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.TRIAL);
        assertThat(subscription.getPeriodStartAt()).isEqualTo(JAN_31);
        assertThat(subscription.getPeriodEndAt()).isEqualTo(LocalDateTime.of(2026, 3, 2, 10, 30));
        assertThat(subscription.isAutoRenew()).isFalse();
    }

    @Test
    void premiumRunsUntilSameDayNextMonthClampedToMonthEnd() {
        assertThat(PlannerSubscription.startPremium(1L, JAN_31).getPeriodEndAt())
                .isEqualTo(LocalDateTime.of(2026, 2, 28, 10, 30));
        assertThat(PlannerSubscription.startPremium(1L, LocalDateTime.of(2028, 1, 31, 9, 0)).getPeriodEndAt())
                .isEqualTo(LocalDateTime.of(2028, 2, 29, 9, 0));
        assertThat(PlannerSubscription.startPremium(1L, LocalDateTime.of(2026, 12, 8, 9, 0)).getPeriodEndAt())
                .isEqualTo(LocalDateTime.of(2027, 1, 8, 9, 0));

        PlannerSubscription premium = PlannerSubscription.startPremium(1L, JAN_31);
        assertThat(premium.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(premium.isAutoRenew()).isTrue();
    }

    @Test
    void periodEndIsExclusiveAndEndedPeriodCountsAsBasicBeforeBatch() {
        PlannerSubscription trial = PlannerSubscription.startTrial(1L, JAN_31);
        LocalDateTime end = trial.getPeriodEndAt();

        assertThat(trial.effectivePlan(end.minusNanos(1000))).isEqualTo(PlanType.TRIAL);
        assertThat(trial.isCurrent(end)).isFalse();
        assertThat(trial.effectivePlan(end)).isEqualTo(PlanType.BASIC);
        assertThat(PlanType.BASIC.feeRateBps()).isEqualTo(5_000);
        assertThat(PlanType.TRIAL.feeRateBps()).isZero();
        assertThat(PlanType.PREMIUM.feeRateBps()).isZero();
    }

    @Test
    void trialCanUpgradeToPremiumFromPaymentTimeButPremiumCannotStartTwice() {
        PlannerSubscription subscription = PlannerSubscription.startTrial(1L, JAN_31);
        LocalDateTime paidAt = JAN_31.plusDays(3);

        subscription.upgradeToPremium(paidAt);

        assertThat(subscription.getPlanType()).isEqualTo(PlanType.PREMIUM);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(subscription.getPeriodStartAt()).isEqualTo(paidAt);
        assertThat(subscription.getPeriodEndAt()).isEqualTo(LocalDateTime.of(2026, 3, 3, 10, 30));
        assertThatThrownBy(() -> subscription.upgradeToPremium(paidAt.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void premiumAutoRenewTogglesBetweenActiveAndCanceledInsidePeriod() {
        PlannerSubscription premium = PlannerSubscription.startPremium(1L, JAN_31);

        premium.changeAutoRenew(false, JAN_31.plusDays(1));
        assertThat(premium.getStatus()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(premium.effectivePlan(JAN_31.plusDays(2))).isEqualTo(PlanType.PREMIUM);

        premium.changeAutoRenew(true, JAN_31.plusDays(2));
        assertThat(premium.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThatThrownBy(() -> premium.changeAutoRenew(false, premium.getPeriodEndAt()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void settleExpiresTrialWithoutAutoRenewAndConvertsTrialWithAutoRenew() {
        PlannerSubscription expiring = PlannerSubscription.startTrial(1L, JAN_31);
        PlannerSubscription converting = PlannerSubscription.startTrial(2L, JAN_31);
        converting.changeAutoRenew(true, JAN_31.plusDays(1));
        LocalDateTime trialEnd = converting.getPeriodEndAt();

        assertThat(expiring.settle(trialEnd.minusSeconds(1))).isFalse();
        assertThat(expiring.settle(trialEnd)).isTrue();
        assertThat(expiring.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(expiring.effectivePlan(trialEnd)).isEqualTo(PlanType.BASIC);

        assertThat(converting.settle(trialEnd)).isTrue();
        assertThat(converting.getPlanType()).isEqualTo(PlanType.PREMIUM);
        assertThat(converting.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(converting.getPeriodStartAt()).isEqualTo(trialEnd);
        assertThat(converting.getPeriodEndAt()).isEqualTo(trialEnd.plusMonths(1));
    }

    @Test
    void settleCatchesUpMissedRenewalsAndExpiresCanceledPremium() {
        PlannerSubscription active = PlannerSubscription.startPremium(1L, LocalDateTime.of(2026, 1, 10, 9, 0));
        PlannerSubscription canceled = PlannerSubscription.startPremium(2L, LocalDateTime.of(2026, 1, 10, 9, 0));
        canceled.changeAutoRenew(false, LocalDateTime.of(2026, 1, 20, 9, 0));

        LocalDateTime now = LocalDateTime.of(2026, 4, 15, 0, 0);
        assertThat(active.settle(now)).isTrue();
        assertThat(active.getPeriodStartAt()).isEqualTo(LocalDateTime.of(2026, 4, 10, 9, 0));
        assertThat(active.getPeriodEndAt()).isEqualTo(LocalDateTime.of(2026, 5, 10, 9, 0));
        assertThat(active.settle(now)).isFalse();

        assertThat(canceled.settle(now)).isTrue();
        assertThat(canceled.getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(canceled.isAutoRenew()).isFalse();
    }
}
