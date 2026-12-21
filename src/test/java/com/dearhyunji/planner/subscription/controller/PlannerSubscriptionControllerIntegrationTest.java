package com.dearhyunji.planner.subscription.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.planner.profile.dto.PlannerOnboardingRequest;
import com.dearhyunji.planner.profile.service.PlannerMeService;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerSubscriptionControllerIntegrationTest {

    private static final String PATH = "/api/planner/me/subscription";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestSetupService guestSetupService;

    @Autowired
    PlannerMeService plannerMeService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void trialPlannerTogglesAutoConversionThenStartsPremium() throws Exception {
        long accountId = planner(true);

        send(patch(PATH), accountId, "{\"autoRenew\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("TRIAL"))
                .andExpect(jsonPath("$.autoRenew").value(true))
                .andExpect(jsonPath("$.premiumEnd").doesNotExist());

        send(post(PATH), accountId, "{\"plan\":\"PREMIUM\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.autoRenew").value(true))
                .andExpect(jsonPath("$.trialUsed").value(true))
                .andExpect(jsonPath("$.trialStart").doesNotExist())
                .andExpect(jsonPath("$.premiumEnd").isNotEmpty());

        send(post(PATH), accountId, "{\"plan\":\"PREMIUM\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_PREMIUM"));

        send(patch(PATH), accountId, "{\"autoRenew\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.plan").value("PREMIUM"))
                .andExpect(jsonPath("$.autoRenew").value(false))
                // 자동 갱신을 꺼도 이번 기간 끝까지는 프리미엄이라 종료일을 계속 준다.
                .andExpect(jsonPath("$.premiumEnd").isNotEmpty());
    }

    @Test
    void rejectsInvalidRequestsAndMissingSubscription() throws Exception {
        long accountId = planner(false);

        send(post(PATH), accountId, "{\"plan\":\"BASIC\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SUBSCRIPTION_PLAN"));
        send(patch(PATH), accountId, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AUTO_RENEW_REQUIRED"));
        send(patch(PATH), accountId, "{\"autoRenew\":false}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBSCRIPTION_NOT_IN_PROGRESS"));
    }

    @Test
    void requiresCsrfToken() throws Exception {
        long accountId = planner(false);

        mockMvc.perform(post(PATH).with(login(accountId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"plan\":\"PREMIUM\"}"))
                .andExpect(status().isForbidden());
    }

    private ResultActions send(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            long accountId,
            String body) throws Exception {
        return mockMvc.perform(request.with(login(accountId)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long planner(boolean startTrial) {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "subscription-api-" + UUID.randomUUID());
        String regionId = regionQueryService.getActiveRegionTree().getFirst().travelZones().getFirst().id();
        guestSetupService.setUp(accountId, new SetupRequest("구독정현", regionId, true, true, true, false));
        plannerMeService.onboard(accountId, new PlannerOnboardingRequest(regionId, startTrial));
        return accountId;
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(
                loginUser, null, loginUser.getAuthorities()));
    }
}
