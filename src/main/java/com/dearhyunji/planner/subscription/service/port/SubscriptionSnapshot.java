package com.dearhyunji.planner.subscription.service.port;

import java.time.LocalDateTime;

import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;

public record SubscriptionSnapshot(
        PlanType plan,
        SubscriptionStatus status,
        boolean trialUsed,
        LocalDateTime trialStart,
        LocalDateTime trialEnd,
        LocalDateTime premiumEnd,
        boolean autoRenew,
        Long premiumMonthlyWon
) {
}
