package com.dearhyunji.planner.profile.service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.planner.profile.dto.PlannerMeResponse;
import com.dearhyunji.planner.profile.dto.PlannerRegionResponse;
import com.dearhyunji.planner.profile.service.port.PlannerProfileSnapshot;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionSnapshot;
import com.dearhyunji.planner.subscription.service.SubscriptionService;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshot;

@Service
public class PlannerMeService {

    private final GuestProfileReader guestProfileReader;
    private final PlannerProfileService plannerProfileService;
    private final SubscriptionService subscriptionService;

    public PlannerMeService(GuestProfileReader guestProfileReader,
            PlannerProfileService plannerProfileService,
            SubscriptionService subscriptionService) {
        this.guestProfileReader = guestProfileReader;
        this.plannerProfileService = plannerProfileService;
        this.subscriptionService = subscriptionService;
    }

    @Transactional(readOnly = true)
    public PlannerMeResponse me(long accountId) {
        Optional<GuestProfileSnapshot> guest = guestProfileReader.findByAccountId(accountId);
        Optional<PlannerProfileSnapshot> planner = plannerProfileService.findByAccountId(accountId);
        SubscriptionSnapshot subscription = subscriptionService.getSnapshot(
                planner.map(PlannerProfileSnapshot::plannerId).orElse(null), accountId);
        return response(guest.map(GuestProfileSnapshot::nickname).orElse(""), planner, subscription);
    }

    private PlannerMeResponse response(String nickname,
            Optional<PlannerProfileSnapshot> planner,
            SubscriptionSnapshot subscription) {
        PlannerRegionResponse region = planner
                .map(profile -> plannerProfileService.getRegisteredRegion(profile.plannerId()))
                .map(PlannerMeService::regionResponse)
                .orElse(null);
        return new PlannerMeResponse(
                true,
                planner.isPresent(),
                nickname,
                region,
                0,
                0,
                subscription.plan(),
                subscription.trialUsed(),
                offset(subscription.trialStart()),
                offset(subscription.trialEnd()),
                subscription.autoRenew(),
                subscription.premiumMonthlyWon()
        );
    }

    private static PlannerRegionResponse regionResponse(RegisteredRegionSnapshot region) {
        return new PlannerRegionResponse(region.groupName(), region.regionName());
    }

    private static OffsetDateTime offset(LocalDateTime value) {
        return value == null ? null : value.atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime();
    }

}
