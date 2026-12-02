package com.dearhyunji.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class LoginRedirectPolicyTest {

    private final LoginRedirectPolicy policy = new LoginRedirectPolicy(
            new LoginRedirectProperties(List.of("http://localhost:5173", "http://localhost:5174")));

    @Test
    void allowedOriginKeepsPathAndQuery() {
        assertThat(policy.resolve("http://localhost:5174/feed?sort=latest"))
                .isEqualTo("http://localhost:5174/feed?sort=latest");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "https://evil.example.com/",
            "http://localhost:5175/",
            "http://localhost/",
            "https://localhost:5173/",
            "http://localhost:5173@evil.example.com/",
            "http://user@localhost:5173/",
            "//evil.example.com/",
            "/feed",
            "javascript:alert(1)",
            "http://localhost:5173/#/admin",
            "http://local host:5173/"
    })
    void anythingElseFallsBackToDefault(String requested) {
        assertThat(policy.resolve(requested)).isEqualTo("http://localhost:5173/");
    }

    @Test
    void loginErrorTargetUsesSameOrigin() {
        assertThat(policy.loginErrorTarget("http://localhost:5174/feed", "OAUTH_LOGIN_FAILED"))
                .isEqualTo("http://localhost:5174/login?error=OAUTH_LOGIN_FAILED");
    }

    @Test
    void emptyAllowListIsRejected() {
        assertThatThrownBy(() -> new LoginRedirectProperties(List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
