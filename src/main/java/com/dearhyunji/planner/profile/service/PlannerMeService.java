package com.dearhyunji.planner.profile.service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.dto.PlannerMeResponse;
import com.dearhyunji.planner.profile.dto.PlannerOnboardingRequest;
import com.dearhyunji.planner.profile.dto.PlannerRegionChangeRequest;
import com.dearhyunji.planner.profile.dto.PlannerRegionResponse;
import com.dearhyunji.planner.profile.service.port.PlannerProfileSnapshot;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionSnapshot;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.SubscriptionErrorCode;
import com.dearhyunji.planner.subscription.dto.AutoRenewRequest;
import com.dearhyunji.planner.subscription.dto.PremiumStartRequest;
import com.dearhyunji.planner.subscription.service.SubscriptionService;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshot;
import com.dearhyunji.region.service.RegionErrorCode;

@Service
public class PlannerMeService {

    /** 아직 현지 등록 전이면 현지력이 없으므로 0으로 둔다. */
    private static final LocalScore NOT_ONBOARDED_SCORE = new LocalScore(0, 0);

    private final GuestProfileReader guestProfileReader;
    private final PlannerProfileService plannerProfileService;
    private final SubscriptionService subscriptionService;
    private final LocalScoreReader localScoreReader;

    public PlannerMeService(GuestProfileReader guestProfileReader,
            PlannerProfileService plannerProfileService,
            SubscriptionService subscriptionService,
            LocalScoreReader localScoreReader) {
        this.guestProfileReader = guestProfileReader;
        this.plannerProfileService = plannerProfileService;
        this.subscriptionService = subscriptionService;
        this.localScoreReader = localScoreReader;
    }

    @Transactional(readOnly = true)
    public PlannerMeResponse me(long accountId) {
        Optional<GuestProfileSnapshot> guest = guestProfileReader.findByAccountId(accountId);
        Optional<PlannerProfileSnapshot> planner = plannerProfileService.findByAccountId(accountId);
        SubscriptionSnapshot subscription = subscriptionService.getSnapshot(
                planner.map(PlannerProfileSnapshot::plannerId).orElse(null), accountId);
        return response(guest.map(GuestProfileSnapshot::nickname).orElse(""), planner, subscription);
    }

    @Transactional
    public PlannerMeResponse onboard(long accountId, PlannerOnboardingRequest request) {
        GuestProfileSnapshot guest = guestProfileReader.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.SETUP_REQUIRED));
        long regionId = parseRegionId(request == null ? null : request.regionId());
        PlannerProfileSnapshot planner = plannerProfileService.onboard(accountId, regionId);
        if (Boolean.TRUE.equals(request.startTrial())) {
            subscriptionService.startTrial(planner.plannerId(), accountId);
        }
        SubscriptionSnapshot subscription = subscriptionService.getSnapshot(planner.plannerId(), accountId);
        return response(guest.nickname(), Optional.of(planner), subscription);
    }

    @Transactional
    public PlannerMeResponse startPremium(long accountId, PremiumStartRequest request) {
        if (request == null || !PlanType.PREMIUM.name().equals(request.plan())) {
            throw new ApiException(SubscriptionErrorCode.INVALID_SUBSCRIPTION_PLAN);
        }
        subscriptionService.startPremium(requirePlannerId(accountId));
        return me(accountId);
    }

    @Transactional
    public PlannerMeResponse changeAutoRenew(long accountId, AutoRenewRequest request) {
        if (request == null || request.autoRenew() == null) {
            throw new ApiException(SubscriptionErrorCode.AUTO_RENEW_REQUIRED);
        }
        subscriptionService.changeAutoRenew(requirePlannerId(accountId), request.autoRenew());
        return me(accountId);
    }

    private long requirePlannerId(long accountId) {
        return plannerProfileService.findByAccountId(accountId)
                .map(PlannerProfileSnapshot::plannerId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND));
    }

    @Transactional
    public PlannerMeResponse changeRegion(long accountId, PlannerRegionChangeRequest request) {
        long regionId = parseRegionId(request == null ? null : request.regionId());
        plannerProfileService.changeRegion(accountId, regionId);
        return me(accountId);
    }

    private PlannerMeResponse response(String nickname,
            Optional<PlannerProfileSnapshot> planner,
            SubscriptionSnapshot subscription) {
        PlannerRegionResponse region = planner
                .map(profile -> plannerProfileService.getRegisteredRegion(profile.plannerId()))
                .map(PlannerMeService::regionResponse)
                .orElse(null);
        LocalScore score = planner.map(profile -> localScore(profile.plannerId())).orElse(NOT_ONBOARDED_SCORE);
        return new PlannerMeResponse(
                true,
                planner.isPresent(),
                nickname,
                region,
                score.score(),
                Math.toIntExact(score.ratingCount()),
                subscription.plan(),
                subscription.trialUsed(),
                offset(subscription.trialStart()),
                offset(subscription.trialEnd()),
                offset(subscription.premiumEnd()),
                subscription.autoRenew(),
                subscription.premiumMonthlyWon()
        );
    }

    /** 후기가 없으면 Review가 사전 평균(50, 0)을 돌려준다. */
    private LocalScore localScore(long plannerId) {
        return localScoreReader.getLocalScores(List.of(plannerId)).get(plannerId);
    }

    private static PlannerRegionResponse regionResponse(RegisteredRegionSnapshot region) {
        return new PlannerRegionResponse(region.groupName(), region.regionName());
    }

    private static OffsetDateTime offset(LocalDateTime value) {
        return value == null ? null : value.atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime();
    }

    private static long parseRegionId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(PlannerProfileErrorCode.REGION_REQUIRED);
        }
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException invalid) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
    }

}
