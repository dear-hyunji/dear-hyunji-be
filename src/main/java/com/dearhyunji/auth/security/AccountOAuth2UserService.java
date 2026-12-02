package com.dearhyunji.auth.security;

import java.util.Map;

import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;

// 제공자에게서 사용자 정보를 받은 직후 실행. 제공자 ID만 뽑아 우리 Account로 바꾼다.
@Component
public class AccountOAuth2UserService implements OAuth2UserService<OAuth2UserRequest, OAuth2User> {

    static final String INVALID_USER_INFO = "invalid_user_info";

    private final OAuth2UserService<OAuth2UserRequest, OAuth2User> delegate;
    private final AccountLinkService accountLinkService;

    public AccountOAuth2UserService(AccountLinkService accountLinkService) {
        this.delegate = new DefaultOAuth2UserService();
        this.accountLinkService = accountLinkService;
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        String registrationId = userRequest.getClientRegistration().getRegistrationId();
        AuthProvider provider = AuthProvider.fromRegistrationId(registrationId)
                .orElseThrow(() -> invalidUserInfo("unsupported provider"));
        OAuth2User oauth2User = delegate.loadUser(userRequest);
        String providerId = extractProviderId(provider, oauth2User.getAttributes());
        long accountId = accountLinkService.findOrCreateAccount(provider, providerId);
        // 세션에는 제공자 정보 원본 말고 accountId만 저장.
        return new LoginUser(accountId, provider);
    }

    // 제공자마다 ID 위치가 다르다: 구글은 sub, 네이버는 response.id.
    // ID가 없으면 계정을 만들 수 없으니 로그인 실패 처리.
    static String extractProviderId(AuthProvider provider, Map<String, Object> attributes) {
        Object raw = switch (provider) {
            case GOOGLE -> attributes.get("sub");
            case NAVER -> attributes.get("response") instanceof Map<?, ?> response ? response.get("id") : null;
        };
        if (raw == null || raw.toString().isBlank()) {
            throw invalidUserInfo("missing provider id");
        }
        return raw.toString();
    }

    private static OAuth2AuthenticationException invalidUserInfo(String description) {
        return new OAuth2AuthenticationException(new OAuth2Error(INVALID_USER_INFO, description, null));
    }
}
