package com.dearhyunji.planner.profile.controller;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.profile.service.port.PlannerProfileSnapshot;
import com.dearhyunji.region.service.RegionQueryService;

/** 내 정보의 현지력은 Review의 LocalScoreReader 값을 그대로 보여 준다. */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerMeLocalScoreTest {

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

    @MockitoBean
    LocalScoreReader localScoreReader;

    @Test
    void 현지_등록을_마쳤으면_내_현지력과_반영_후기_수를_보여_준다() throws Exception {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "score-" + UUID.randomUUID());
        String regionId = regionQueryService.getActiveRegionTree().getFirst().travelZones().getFirst().id();
        guestSetupService.setUp(accountId, new SetupRequest("점수정현", regionId, true, true, true, false));
        PlannerProfileSnapshot planner = plannerProfileService.onboard(accountId, Long.parseLong(regionId));
        given(localScoreReader.getLocalScores(anyList()))
                .willReturn(Map.of(planner.plannerId(), new LocalScore(73, 12)));

        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        mockMvc.perform(get("/api/planner/me").with(authentication(
                        new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.localScore").value(73))
                .andExpect(jsonPath("$.ratingCount").value(12));

        verify(localScoreReader).getLocalScores(List.of(planner.plannerId()));
    }
}
