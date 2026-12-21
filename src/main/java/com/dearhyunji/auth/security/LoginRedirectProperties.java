package com.dearhyunji.auth.security;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

// 로그인 후 돌아가도 되는 프론트 주소 목록(AUTH_ALLOWED_REDIRECT_ORIGINS).
// 비어 있으면 갈 곳이 없으니 서버 시작 때 바로 실패시킨다.
@ConfigurationProperties(prefix = "app.auth")
public record LoginRedirectProperties(List<String> allowedRedirectOrigins) {

    public LoginRedirectProperties {
        if (allowedRedirectOrigins == null || allowedRedirectOrigins.isEmpty()) {
            throw new IllegalArgumentException("app.auth.allowed-redirect-origins must not be empty");
        }
        allowedRedirectOrigins = List.copyOf(allowedRedirectOrigins);
    }
}
