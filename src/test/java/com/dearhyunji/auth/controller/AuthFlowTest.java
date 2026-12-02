package com.dearhyunji.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class AuthFlowTest {

    private static final String REDIRECT_ATTRIBUTE =
            "com.dearhyunji.auth.security.RedirectSavingAuthorizationRequestResolver.REDIRECT";

    @Autowired
    MockMvc mockMvc;

    @Test
    void anonymousMeIsLoggedOut() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(false))
                .andExpect(jsonPath("$.setupDone").value(false));
    }

    @Test
    void mockLoginThenMeThenLogout() throws Exception {
        MvcResult login = mockMvc.perform(withCsrf(post("/api/auth/google/mock-login").param("user", "flow")))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(cookie().maxAge("XSRF-TOKEN", 0))
                .andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(session).isNotNull();

        mockMvc.perform(get("/api/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loggedIn").value(true))
                .andExpect(jsonPath("$.setupDone").value(false));

        mockMvc.perform(withCsrf(post("/api/auth/logout").session(session)))
                .andExpect(status().isNoContent());
        assertThat(session.isInvalid()).isTrue();

        mockMvc.perform(get("/api/me").session(new MockHttpSession()))
                .andExpect(jsonPath("$.loggedIn").value(false));
    }

    @Test
    void mockLoginNeedsCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/google/mock-login"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    void unknownProviderIsNotFound() throws Exception {
        mockMvc.perform(withCsrf(post("/api/auth/kakao/mock-login")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void authorizationStartRedirectsToProviderAndSavesAllowedTarget() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/naver")
                        .param("redirect", "http://localhost:5174/feed"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).startsWith("https://nid.naver.com/oauth2.0/authorize");
        assertThat(result.getRequest().getSession().getAttribute(REDIRECT_ATTRIBUTE))
                .isEqualTo("http://localhost:5174/feed");
    }

    @Test
    void authorizationStartReplacesForeignTargetWithDefault() throws Exception {
        MvcResult result = mockMvc.perform(get("/oauth2/authorization/google")
                        .param("redirect", "https://evil.example.com/steal"))
                .andExpect(status().is3xxRedirection())
                .andReturn();

        assertThat(result.getResponse().getRedirectedUrl()).startsWith("https://accounts.google.com/");
        assertThat(result.getRequest().getSession().getAttribute(REDIRECT_ATTRIBUTE))
                .isEqualTo("http://localhost:5173/");
    }

    @Test
    void callbackWithoutAuthorizationRequestGoesBackWithStateError() throws Exception {
        mockMvc.perform(get("/login/oauth2/code/google").param("code", "x").param("state", "forged"))
                .andExpect(status().is3xxRedirection())
                .andExpect(result -> assertThat(result.getResponse().getRedirectedUrl())
                        .isEqualTo("http://localhost:5173/login?error=OAUTH_STATE_INVALID"));
    }

    @Test
    void defaultLoginPageIsNotServed() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    void protectedApiStillReturnsJson401() throws Exception {
        mockMvc.perform(get("/api/me/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");
        assertThat(csrfCookie).isNotNull();
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
