package com.dearhyunji.planner.subscription.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class PlannerSubscriptionTest {

    @Test
    void trialEndsExactlyThirtyDaysAfterItStarts() {
        LocalDateTime startedAt = LocalDateTime.of(2026, 1, 31, 10, 30);

        PlannerSubscription subscription = PlannerSubscription.startTrial(1L, startedAt);

        assertThat(subscription.getPlanType()).isEqualTo(PlanType.TRIAL);
        assertThat(subscription.getStatus()).isEqualTo(SubscriptionStatus.TRIAL);
        assertThat(subscription.getPeriodStartAt()).isEqualTo(startedAt);
        assertThat(subscription.getPeriodEndAt()).isEqualTo(LocalDateTime.of(2026, 3, 2, 10, 30));
        assertThat(subscription.isAutoRenew()).isFalse();
    }
}
