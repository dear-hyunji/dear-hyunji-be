package com.dearhyunji.guest.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class GuestSetupFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void setupCreatesProfileTermsAndWallet() throws Exception {
        MockHttpSession session = login("setup-ok");
        long zoneId = guestFixture.travelZoneId();

        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"바다보는유빈\",\"regionId\":\"" + zoneId + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true,\"marketing\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(true))
                .andExpect(jsonPath("$.setupDone").value(true))
                .andExpect(jsonPath("$.nickname").value("바다보는유빈"))
                .andExpect(jsonPath("$.region.regionId").value(String.valueOf(zoneId)))
                .andExpect(jsonPath("$.region.group").isNotEmpty())
                .andExpect(jsonPath("$.region.travelZone").isNotEmpty())
                .andExpect(jsonPath("$.regionChangedAt").isNotEmpty());

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.setupDone").value(true))
                .andExpect(jsonPath("$.region.regionId").value(String.valueOf(zoneId)));

        Long profileId = jdbcTemplate.queryForObject(
                "select p.id from guest_profiles p where p.nickname = '바다보는유빈'", Long.class);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from wallets where guest_profile_id = ?", Integer.class, profileId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from terms_agreements t join guest_profiles p on p.account_id = t.account_id"
                        + " where p.id = ?", Integer.class, profileId)).isEqualTo(4);
    }

    @Test
    void secondSetupIsRejected() throws Exception {
        MockHttpSession session = login("setup-twice");
        String body = "{\"nickname\":\"두번유빈\",\"regionId\":\"" + guestFixture.travelZoneId() + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true,\"marketing\":false}";
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_ALREADY_DONE"));
    }

    @Test
    void invalidInputsAreRejected() throws Exception {
        MockHttpSession session = login("setup-invalid");
        long zoneId = guestFixture.travelZoneId();

        expectError(session, "{\"nickname\":\"a\",\"regionId\":\"" + zoneId + "\"}", 400, "INVALID_NICKNAME");
        expectError(session, "{\"nickname\":\"유빈!!\",\"regionId\":\"" + zoneId + "\"}", 400, "INVALID_NICKNAME");
        expectError(session, "{\"nickname\":\"정상유빈\",\"regionId\":\"\"}", 400, "REGION_REQUIRED");
        expectError(session, "{\"nickname\":\"정상유빈\",\"regionId\":\"abc\"}", 400, "REGION_INVALID");
        expectError(session, "{\"nickname\":\"정상유빈\",\"regionId\":\"" + Long.MAX_VALUE + "\"}",
                400, "REGION_INVALID");
        expectError(session, "{\"nickname\":\"정상유빈\",\"regionId\":\"" + guestFixture.regionGroupId() + "\"}",
                400, "REGION_INVALID");

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.setupDone").value(false));
    }

    @Test
    void missingRequiredTermsAreRejected() throws Exception {
        MockHttpSession session = login("setup-terms");
        String zone = "\"regionId\":\"" + guestFixture.travelZoneId() + "\"";

        expectError(session, "{\"nickname\":\"약관유빈\"," + zone + ",\"marketing\":true}",
                400, "REQUIRED_TERMS_NOT_AGREED");
        expectError(session, "{\"nickname\":\"약관유빈\"," + zone
                + ",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":false}", 400, "REQUIRED_TERMS_NOT_AGREED");
        expectError(session, "{\"nickname\":\"약관유빈\"," + zone
                + ",\"ageOver14\":false,\"serviceTerms\":true,\"privacyPolicy\":true}", 400, "REQUIRED_TERMS_NOT_AGREED");

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(jsonPath("$.setupDone").value(false));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from guest_profiles where nickname = '약관유빈'", Integer.class)).isZero();
    }

    @Test
    void setupNeedsLogin() throws Exception {
        mockMvc.perform(withCsrf(post("/api/me/setup"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"유빈\",\"regionId\":\"1\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private void expectError(MockHttpSession session, String body, int status, String code) throws Exception {
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code));
    }

    private MockHttpSession login(String user) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn()
                .getRequest()
                .getSession(false);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
