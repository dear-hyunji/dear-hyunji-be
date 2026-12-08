package com.dearhyunji.guest.proposal;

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
class UnlockControllerTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void 키_없으면_400_칸_열기는_아직_400_없는_제안서는_404_로그인_안_하면_401() throws Exception {
        MockHttpSession session = loginWithSetup("unlock-http");

        mockMvc.perform(withCsrf(post("/api/proposals/1/unlocks").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"ALL\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REQUIRED"));
        mockMvc.perform(withCsrf(post("/api/proposals/1/unlocks").session(session))
                        .header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"SLOT\",\"slotId\":\"3\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SLOT_UNLOCK_NOT_SUPPORTED"));
        mockMvc.perform(withCsrf(post("/api/proposals/1/unlocks").session(session))
                        .header("Idempotency-Key", "k2")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"ALL\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROPOSAL_NOT_FOUND"));
        mockMvc.perform(withCsrf(post("/api/proposals/1/unlocks"))
                        .header("Idempotency-Key", "k3")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"scope\":\"ALL\"}"))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(
                        withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"열람유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
