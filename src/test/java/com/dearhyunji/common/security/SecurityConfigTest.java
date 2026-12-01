package com.dearhyunji.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

// SecurityConfig 규칙이 실제로 그렇게 동작하는지 확인 (docs/auth.md 권한표·CSRF)
// 아직 컨트롤러가 없는 주소는 보안을 통과하면 404, 막히면 401/403
@ActiveProfiles("test")
@SpringBootTest
// 서버를 띄우지 않고 가짜 HTTP 요청을 보내는 MockMvc 사용
@AutoConfigureMockMvc
class SecurityConfigTest {

    @Autowired
    MockMvc mockMvc;

    // 1. /api/csrf는 로그인 없이 204 + XSRF-TOKEN 쿠키
    @Test
    void csrfEndpointIsPublicAndIssuesReadableTokenCookie() throws Exception {
        MockHttpServletResponse response = mockMvc.perform(get("/api/csrf"))
                .andExpect(status().isNoContent())
                .andReturn()
                .getResponse();

        Cookie cookie = response.getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        // 프론트 JS가 읽어야 하므로 HttpOnly=false
        assertThat(cookie.isHttpOnly()).isFalse();
    }

    // 2. 공개 GET 3개는 로그인 없이 통과 (401이 아니면 됨)
    @Test
    void publicReadEndpointsDoNotRequireLogin() throws Exception {
        mockMvc.perform(get("/api/regions")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/trip-requests")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/charge-packages")).andExpect(status().isNotFound());
    }

    // 3. 로그인 안 하고 보호 API 호출 → 401 LOGIN_REQUIRED JSON
    @Test
    void anonymousApiRequestGetsLoginRequiredJson() throws Exception {
        mockMvc.perform(get("/api/me/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    // 4. 로그인 사용자는 보안 통과 (user()는 테스트용 가짜 로그인)
    @Test
    void authenticatedApiRequestPassesSecurity() throws Exception {
        mockMvc.perform(get("/api/me/wallet").with(user("guest")))
                .andExpect(status().isNotFound());
    }

    // 5. 로그인했어도 CSRF 토큰 없이 POST → 403 CSRF_INVALID
    @Test
    void stateChangingRequestWithoutCsrfTokenGetsCsrfInvalidJson() throws Exception {
        mockMvc.perform(post("/api/trip-requests").with(user("guest")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    // 6. 프론트 실제 흐름 재현: /api/csrf 쿠키 값을 X-XSRF-TOKEN 헤더에 넣으면 CSRF 통과
    @Test
    void stateChangingRequestWithIssuedCsrfTokenPassesCsrfCheck() throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");

        int status = mockMvc.perform(post("/api/trip-requests")
                        .with(user("guest"))
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andReturn()
                .getResponse()
                .getStatus();

        // 컨트롤러가 없어 404/405가 나올 수 있으니 401·403만 아니면 성공
        assertThat(status).isNotIn(401, 403);
    }

    // 7. /api 밖의 주소는 로그인해도 403 FORBIDDEN
    @Test
    void nonApiPathIsDenied() throws Exception {
        mockMvc.perform(get("/actuator/env").with(user("guest")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
