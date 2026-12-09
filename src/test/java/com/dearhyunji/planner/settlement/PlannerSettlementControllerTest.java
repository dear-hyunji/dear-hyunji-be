package com.dearhyunji.planner.settlement;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerSettlementControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void 월별_정산을_돌려주고_month_형식이_틀리면_400() throws Exception {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "settle-api-" + UUID.randomUUID());
        plannerProfileService.onboard(accountId, guestFixture.travelZoneId());

        mockMvc.perform(get("/api/planner/me/settlements").param("month", "2026-01").with(login(accountId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-01"))
                .andExpect(jsonPath("$.months").isArray())
                .andExpect(jsonPath("$.revenueWon").value(0))
                .andExpect(jsonPath("$.rows.length()").value(0));
        mockMvc.perform(get("/api/planner/me/settlements").param("month", "2026/01").with(login(accountId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }
}
