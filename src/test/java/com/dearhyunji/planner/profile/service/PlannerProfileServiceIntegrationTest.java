package com.dearhyunji.planner.profile.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.service.port.PlannerProfileSnapshot;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionSnapshot;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.service.RegionErrorCode;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
class PlannerProfileServiceIntegrationTest {

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void onboardsAccountAndProvidesRegisteredRegion() {
        long accountId = account();
        RegionOptionResponse travelZone = firstGroup().travelZones().getFirst();

        PlannerProfileSnapshot profile = plannerProfileService.onboard(accountId, Long.parseLong(travelZone.id()));
        RegisteredRegionSnapshot region = plannerProfileService.getRegisteredRegion(profile.plannerId());

        assertThat(plannerProfileService.isOnboarded(accountId)).isTrue();
        assertThat(plannerProfileService.findByAccountId(accountId)).contains(profile);
        assertThat(region.plannerId()).isEqualTo(profile.plannerId());
        assertThat(region.regionId()).isEqualTo(Long.parseLong(travelZone.id()));
        assertThat(region.regionCode()).isEqualTo(travelZone.code());
        assertThat(region.regionName()).isEqualTo(travelZone.name());
        assertThat(region.groupName()).isEqualTo(firstGroup().name());
    }

    @Test
    void rejectsDuplicateOnboarding() {
        long accountId = account();
        long regionId = Long.parseLong(firstGroup().travelZones().getFirst().id());
        plannerProfileService.onboard(accountId, regionId);

        assertThatThrownBy(() -> plannerProfileService.onboard(accountId, regionId))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        .isEqualTo(PlannerProfileErrorCode.PLANNER_ALREADY_ONBOARDED));
    }

    @Test
    void rejectsRegionGroupDuringOnboarding() {
        long accountId = account();
        long groupId = Long.parseLong(firstGroup().id());

        assertThatThrownBy(() -> plannerProfileService.onboard(accountId, groupId))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        .isEqualTo(RegionErrorCode.REGION_INVALID));
        assertThat(plannerProfileService.isOnboarded(accountId)).isFalse();
    }

    private long account() {
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "planner-" + UUID.randomUUID());
    }

    private RegionGroupResponse firstGroup() {
        return regionQueryService.getActiveRegionTree().getFirst();
    }
}
