package com.dearhyunji.auth.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.WebAttributes;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

// 로그인 성공 → 저장해 둔 프론트 주소로 redirect. 프로필은 프론트가 GET /api/me로 다시 조회.
@Component
public class OAuthLoginSuccessHandler implements AuthenticationSuccessHandler {

    private final LoginRedirectPolicy redirectPolicy;

    public OAuthLoginSuccessHandler(LoginRedirectPolicy redirectPolicy) {
        this.redirectPolicy = redirectPolicy;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException {
        String target = RedirectSavingAuthorizationRequestResolver.popSavedRedirect(request, redirectPolicy);
        var session = request.getSession(false);
        if (session != null) {
            // 이전 실패 기록이 세션에 남아 있으면 지운다.
            session.removeAttribute(WebAttributes.AUTHENTICATION_EXCEPTION);
        }
        response.sendRedirect(target);
    }
}
