package com.dearhyunji.guest.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class WithdrawFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Test
    void 탈퇴하면_세션이_끊기고_닉네임은_탈퇴한_사용자로_모집_중_의뢰서는_마감된다() throws Exception {
        MockHttpSession session = setUp("withdraw-basic");
        long accountId = accountId("withdraw-basic");
        long requestId = openRequest(accountId);

        withdraw(session).andExpect(status().isNoContent());

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(false));
        assertThat(jdbcTemplate.queryForObject("select withdrawn_at from accounts where id = ?",
                LocalDateTime.class, accountId)).isNotNull();
        assertThat(jdbcTemplate.queryForObject("select nickname from guest_profiles where account_id = ?",
                String.class, accountId)).isEqualTo("(탈퇴한 사용자)");
        assertThat(jdbcTemplate.queryForObject("select status from trip_requests where id = ?",
                String.class, requestId)).isEqualTo("CLOSED");
        assertThat(jdbcTemplate.queryForObject("select count(*) from oauth_identities where account_id = ?",
                Long.class, accountId)).isZero();
        // 행은 지우지 않는다(연쇄 삭제 없음).
        assertThat(jdbcTemplate.queryForObject("select count(*) from trip_requests where id = ?",
                Long.class, requestId)).isOne();

        // 같은 소셜 계정으로 다시 오면 새 계정으로 가입된다.
        login("withdraw-basic");
        assertThat(accountId("withdraw-basic")).isNotEqualTo(accountId);
    }

    @Test
    void 다른_기기에_남은_세션도_탈퇴_뒤에는_401() throws Exception {
        MockHttpSession first = setUp("withdraw-other-device");
        MockHttpSession second = login("withdraw-other-device");

        withdraw(first).andExpect(status().isNoContent());

        mockMvc.perform(withCsrf(patch("/api/me/nickname").session(second))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"다시유빈\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/me").session(second))
                .andExpect(jsonPath("$.loggedIn").value(false));
    }

    @Test
    void 끝나지_않은_결제가_있으면_409이고_아무것도_바뀌지_않는다() throws Exception {
        MockHttpSession session = setUp("withdraw-payment");
        long accountId = accountId("withdraw-payment");
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("""
                insert into payments (guest_profile_id, charge_package_id, idempotency_key, request_hash, amount_won,
                                      stamps, bonus_stamps, status, created_at, updated_at)
                values ((select id from guest_profiles where account_id = ?),
                        (select min(id) from charge_packages), 'withdraw-key', 'hash', 1000, 10, 0, 'UNKNOWN', ?, ?)
                """, accountId, now, now);

        withdraw(session)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_IN_PROGRESS"));
        assertThat(jdbcTemplate.queryForObject("select withdrawn_at from accounts where id = ?",
                LocalDateTime.class, accountId)).isNull();
        mockMvc.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.loggedIn").value(true));
    }

    @Test
    void 현지로_활동_중인_계정은_409() throws Exception {
        MockHttpSession session = setUp("withdraw-planner");
        plannerProfileService.onboard(accountId("withdraw-planner"), guestFixture.travelZoneId());

        withdraw(session)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLANNER_PROFILE_EXISTS"));
    }

    @Test
    void 첫_설정_전에도_탈퇴할_수_있고_로그인_전이면_401() throws Exception {
        MockHttpSession session = login("withdraw-before-setup");
        long accountId = accountId("withdraw-before-setup");

        withdraw(session).andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject("select withdrawn_at from accounts where id = ?",
                LocalDateTime.class, accountId)).isNotNull();

        mockMvc.perform(withCsrf(delete("/api/me"))).andExpect(status().isUnauthorized());
    }

    long openRequest(long accountId) {
        LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(10);
        return tripRequestCommandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(2))),
                2, 0, List.of("먹거리"), 100000, List.of(), "", List.of(), null));
    }

    long accountId(String user) {
        return jdbcTemplate.queryForObject(
                "select account_id from oauth_identities where provider = 'NAVER' and provider_id = ?",
                Long.class, "mock:" + user);
    }

    ResultActions withdraw(MockHttpSession session) throws Exception {
        return mockMvc.perform(withCsrf(delete("/api/me").session(session)));
    }

    MockHttpSession setUp(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"탈퇴유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    MockHttpSession login(String user) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn()
                .getRequest()
                .getSession(false);
    }

    MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
