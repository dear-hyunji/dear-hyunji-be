package com.dearhyunji.planner.profile.dto;

import java.time.OffsetDateTime;

import com.dearhyunji.planner.subscription.domain.PlanType;

public record PlannerMeResponse(
        boolean loggedIn,
        boolean onboarded,
        String nickname,
        PlannerRegionResponse region,
        int localScore,
        int ratingCount,
        PlanType plan,
        boolean trialUsed,
        OffsetDateTime trialStart,
        OffsetDateTime trialEnd,
        OffsetDateTime premiumEnd,
        boolean autoRenew,
        Long premiumMonthlyWon
) {
}
