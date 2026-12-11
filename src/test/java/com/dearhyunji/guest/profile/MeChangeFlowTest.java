package com.dearhyunji.guest.profile;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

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
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class MeChangeFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 닉네임은_앞뒤_공백을_자르고_바꾸며_규칙에_안_맞으면_400() throws Exception {
        MockHttpSession session = setUp("me-nickname");

        change(session, "nickname", "{\"nickname\":\"  새이름유빈 \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("새이름유빈"));
        change(session, "nickname", "{\"nickname\":\"a\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));
        change(session, "nickname", "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NICKNAME"));
    }

    @Test
    void 지역은_마지막으로_바꾼_뒤_30일이_지나야_바꾼다() throws Exception {
        MockHttpSession session = setUp("me-region");
        long other = otherZoneId();

        change(session, "region", region(other))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("REGION_CHANGE_TOO_SOON"))
                .andExpect(jsonPath("$.message").value("지역은 30일에 한 번만 바꿀 수 있어요. 30일 뒤에 다시 해 주세요."));
        change(session, "region", region(guestFixture.travelZoneId()))
                .andExpect(status().isOk());

        movePastChange("me-region");
        change(session, "region", region(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.region.regionId").value(String.valueOf(other)));
        change(session, "region", region(guestFixture.travelZoneId()))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void 지금_지역이_비활성이_돼도_같은_지역을_보내면_200() throws Exception {
        MockHttpSession session = setUp("me-region-inactive");
        long zone = guestFixture.travelZoneId();
        jdbcTemplate.update("update regions set active = false where id = ?", zone);
        try {
            change(session, "region", region(zone))
                    .andExpect(status().isOk());
        } finally {
            jdbcTemplate.update("update regions set active = true where id = ?", zone);
        }
    }

    @Test
    void 지역_입력이_잘못되면_400() throws Exception {
        MockHttpSession session = setUp("me-region-invalid");

        change(session, "region", "{\"regionId\":\"\"}")
                .andExpect(jsonPath("$.code").value("REGION_REQUIRED"));
        change(session, "region", "{\"regionId\":\"abc\"}")
                .andExpect(jsonPath("$.code").value("REGION_INVALID"));
        change(session, "region", region(guestFixture.regionGroupId()))
                .andExpect(jsonPath("$.code").value("REGION_INVALID"));
    }

    @Test
    void 설정_전이면_409_로그인_전이면_401() throws Exception {
        MockHttpSession session = login("me-before-setup");
        change(session, "nickname", "{\"nickname\":\"설정전유빈\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
        change(session, "region", region(guestFixture.travelZoneId()))
                .andExpect(status().isConflict());

        mockMvc.perform(withCsrf(patch("/api/me/nickname"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"유빈\"}"))
                .andExpect(status().isUnauthorized());
    }

    MockHttpSession setUp(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"처음유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    ResultActions change(MockHttpSession session, String field, String body) throws Exception {
        return mockMvc.perform(withCsrf(patch("/api/me/" + field).session(session))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    static String region(long regionId) {
        return "{\"regionId\":\"" + regionId + "\"}";
    }

    long otherZoneId() {
        return jdbcTemplate.queryForObject("select min(id) from regions where type = 'TRAVEL_ZONE' and active = true "
                + "and id <> ?", Long.class, guestFixture.travelZoneId());
    }

    void movePastChange(String user) {
        LocalDateTime past = LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusDays(31);
        jdbcTemplate.update("update guest_profiles set region_changed_at = ? where account_id = "
                + "(select account_id from oauth_identities where provider = 'NAVER' and provider_id = ?)", past, "mock:" + user);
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
