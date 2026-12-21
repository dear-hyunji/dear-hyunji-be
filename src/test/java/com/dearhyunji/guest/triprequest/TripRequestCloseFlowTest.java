package com.dearhyunji.guest.triprequest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;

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

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.support.GuestFixture;
import com.jayway.jsonpath.JsonPath;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class TripRequestCloseFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void 주인은_모집_중인_의뢰서를_마감하고_두_번째는_409() throws Exception {
        MockHttpSession owner = loginWithSetup("close-owner");
        long id = create(owner);

        mockMvc.perform(withCsrf(post("/api/trip-requests/" + id + "/close").session(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(String.valueOf(id)))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.editable").value(false));

        mockMvc.perform(withCsrf(post("/api/trip-requests/" + id + "/close").session(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    @Test
    void 남의_의뢰서는_403_없는_의뢰서는_404_로그인_안_하면_401() throws Exception {
        MockHttpSession owner = loginWithSetup("close-owner-2");
        MockHttpSession other = loginWithSetup("close-other");
        long id = create(owner);

        mockMvc.perform(withCsrf(post("/api/trip-requests/" + id + "/close").session(other)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(withCsrf(post("/api/trip-requests/999999999/close").session(other)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(withCsrf(post("/api/trip-requests/" + id + "/close")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    private long create(MockHttpSession session) throws Exception {
        LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(25);
        String body = "{\"regions\":[{\"regionId\":\"" + guestFixture.travelZoneId() + "\",\"startDate\":\"" + start
                + "\",\"endDate\":\"" + start.plusDays(1) + "\"}],\"women\":1,\"men\":0,\"purposes\":[\"먹거리\"],"
                + "\"budgetPerPersonWon\":0}";
        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(JsonPath.read(response, "$.id"));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(
                        withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"마감유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
