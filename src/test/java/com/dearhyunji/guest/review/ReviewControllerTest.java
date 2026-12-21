package com.dearhyunji.guest.review;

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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class ReviewControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void 안_연_제안서는_403_로그인_안_하면_401() throws Exception {
        MockHttpSession session = loginWithSetup("review-http");

        mockMvc.perform(get("/api/proposals/1/review-target").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_UNLOCKED"));
        mockMvc.perform(withCsrf(post("/api/proposals/abc/reviews").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":80,\"text\":\"\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_UNLOCKED"));
        mockMvc.perform(withCsrf(post("/api/proposals/1/reviews"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"score\":80,\"text\":\"\"}"))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(
                        withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"후기유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
