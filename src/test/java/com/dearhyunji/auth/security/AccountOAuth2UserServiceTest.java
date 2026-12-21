package com.dearhyunji.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;

import com.dearhyunji.auth.domain.AuthProvider;

class AccountOAuth2UserServiceTest {

    @Test
    void googleUsesSub() {
        assertThat(AccountOAuth2UserService.extractProviderId(AuthProvider.GOOGLE, Map.of("sub", "1234")))
                .isEqualTo("1234");
    }

    @Test
    void naverUsesNestedResponseId() {
        Map<String, Object> attributes = Map.of("resultcode", "00", "response", Map.of("id", "naver-abc"));
        assertThat(AccountOAuth2UserService.extractProviderId(AuthProvider.NAVER, attributes))
                .isEqualTo("naver-abc");
    }

    @Test
    void missingIdIsRejected() {
        assertThatThrownBy(() -> AccountOAuth2UserService.extractProviderId(AuthProvider.NAVER, Map.of("response", "x")))
                .isInstanceOf(OAuth2AuthenticationException.class);
        assertThatThrownBy(() -> AccountOAuth2UserService.extractProviderId(AuthProvider.GOOGLE, Map.of("sub", " ")))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }

    @Test
    void emailIsNeverUsedAsIdentity() {
        assertThatThrownBy(() -> AccountOAuth2UserService.extractProviderId(
                        AuthProvider.GOOGLE, Map.of("email", "someone@example.com")))
                .isInstanceOf(OAuth2AuthenticationException.class);
    }
}
