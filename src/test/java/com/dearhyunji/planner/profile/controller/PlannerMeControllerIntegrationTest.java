package com.dearhyunji.planner.profile.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.auth.service.port.TrialSubjectReader;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.subscription.domain.TrialUsage;
import com.dearhyunji.planner.subscription.repository.TrialUsageRepository;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerMeControllerIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestSetupService guestSetupService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @Autowired
    TrialSubjectReader trialSubjectReader;

    @Autowired
    TrialUsageRepository trialUsageRepository;

    @Test
    void returnsGuestNicknameBeforePlannerOnboarding() throws Exception {
        long accountId = guestAccount("현지정현");

        mockMvc.perform(get("/api/planner/me").with(login(accountId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(true))
                .andExpect(jsonPath("$.onboarded").value(false))
                .andExpect(jsonPath("$.nickname").value("현지정현"))
                .andExpect(jsonPath("$.region").doesNotExist())
                .andExpect(jsonPath("$.localScore").value(0))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.plan").value("BASIC"))
                .andExpect(jsonPath("$.trialUsed").value(false))
                .andExpect(jsonPath("$.premiumMonthlyWon").value(9900));
    }

    @Test
    void onboardsPlannerAndStartsTrialInOneTransaction() throws Exception {
        long accountId = guestAccount("체험정현");
        RegionOptionResponse region = regions()[0];

        mockMvc.perform(post("/api/planner/me/onboarding")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regionId\":\"" + region.id() + "\",\"startTrial\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onboarded").value(true))
                .andExpect(jsonPath("$.nickname").value("체험정현"))
                .andExpect(jsonPath("$.region.travelZone").value(region.name()))
                // 후기가 아직 없으면 현지력은 사전 평균 50, 반영 후기 0개다.
                .andExpect(jsonPath("$.localScore").value(50))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.plan").value("TRIAL"))
                .andExpect(jsonPath("$.trialUsed").value(true))
                .andExpect(jsonPath("$.trialStart").isNotEmpty())
                .andExpect(jsonPath("$.trialEnd").isNotEmpty())
                .andExpect(jsonPath("$.autoRenew").value(false));

        mockMvc.perform(get("/api/planner/me").with(login(accountId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("TRIAL"));
    }

    @Test
    void rollsBackPlannerProfileWhenTrialWasAlreadyUsed() throws Exception {
        long accountId = guestAccount("재체험정현");
        String subjectKey = trialSubjectReader.getTrialSubjectKey(accountId);
        trialUsageRepository.saveAndFlush(TrialUsage.record(subjectKey, LocalDateTime.now()));

        mockMvc.perform(post("/api/planner/me/onboarding")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regionId\":\"" + regions()[0].id() + "\",\"startTrial\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TRIAL_ALREADY_USED"));

        assertThat(plannerProfileService.isOnboarded(accountId)).isFalse();
    }

    @Test
    void rejectsRegionChangeDuringThirtyDayCooldown() throws Exception {
        long accountId = guestAccount("지역정현");
        RegionOptionResponse[] regions = regions();
        plannerProfileService.onboard(accountId, Long.parseLong(regions[0].id()));

        mockMvc.perform(patch("/api/planner/me/region")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regionId\":\"" + regions[1].id() + "\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("REGION_CHANGE_TOO_SOON"));
    }

    @Test
    void requiresGuestSetupBeforePlannerOnboarding() throws Exception {
        long accountId = account();

        mockMvc.perform(post("/api/planner/me/onboarding")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regionId\":\"" + regions()[0].id() + "\",\"startTrial\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
    }

    @Test
    void plannerMeRequiresLogin() throws Exception {
        mockMvc.perform(get("/api/planner/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private long guestAccount(String nickname) {
        long accountId = account();
        guestSetupService.setUp(accountId, new SetupRequest(
                nickname,
                regions()[0].id(),
                true,
                true,
                true,
                false
        ));
        return accountId;
    }

    private long account() {
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "planner-api-" + UUID.randomUUID());
    }

    private RegionOptionResponse[] regions() {
        return regionQueryService.getActiveRegionTree().stream()
                .flatMap(group -> group.travelZones().stream())
                .limit(2)
                .toArray(RegionOptionResponse[]::new);
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(
                loginUser, null, loginUser.getAuthorities()));
    }
}
