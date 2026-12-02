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
        return new LoginUser(accountId, provider);
    }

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
