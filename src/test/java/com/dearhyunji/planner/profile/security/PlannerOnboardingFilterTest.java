package com.dearhyunji.planner.profile.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(PlannerOnboardingFilterTest.PlannerSecurityTestController.class)
class PlannerOnboardingFilterTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void blocksPlannerSubPathBeforeOnboarding() throws Exception {
        long accountId = account();

        mockMvc.perform(get("/api/planner/me/security-test").with(login(accountId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void blocksPlannerPathOutsideMeBeforeOnboarding() throws Exception {
        long accountId = account();

        mockMvc.perform(get("/api/planner/security-test").with(login(accountId)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void allowsPlannerSubPathAfterOnboarding() throws Exception {
        long accountId = account();
        long regionId = Long.parseLong(regionQueryService.getActiveRegionTree()
                .getFirst().travelZones().getFirst().id());
        plannerProfileService.onboard(accountId, regionId);

        mockMvc.perform(get("/api/planner/me/security-test").with(login(accountId)))
                .andExpect(status().isNoContent());
    }

    @Test
    void allowsProfileLookupAndOnboardingBeforeOnboarding() throws Exception {
        long accountId = account();

        mockMvc.perform(get("/api/planner/me").with(login(accountId)))
                .andExpect(status().isOk());
        String regionId = regionQueryService.getActiveRegionTree()
                .getFirst().travelZones().getFirst().id();
        mockMvc.perform(post("/api/planner/me/onboarding")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"regionId\":\"" + regionId + "\",\"startTrial\":false}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
    }

    private long account() {
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "planner-security-" + UUID.randomUUID());
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(
                loginUser, null, loginUser.getAuthorities()));
    }

    @RestController
    @RequestMapping({"/api/planner/me/security-test", "/api/planner/security-test"})
    static class PlannerSecurityTestController {

        @GetMapping
        ResponseEntity<Void> get() {
            return ResponseEntity.noContent().build();
        }
    }
}
