package com.dearhyunji.auth.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

// 로그인 시작(/oauth2/authorization/{provider}?redirect=...) 때 돌아갈 주소를 세션에 저장.
// 제공자 갔다 오면 쿼리가 사라지니까 미리 저장해 둔다.
public class RedirectSavingAuthorizationRequestResolver implements OAuth2AuthorizationRequestResolver {

    static final String REDIRECT_PARAMETER = "redirect";
    static final String REDIRECT_SESSION_ATTRIBUTE = RedirectSavingAuthorizationRequestResolver.class.getName() + ".REDIRECT";

    private final OAuth2AuthorizationRequestResolver delegate;
    private final LoginRedirectPolicy redirectPolicy;

    public RedirectSavingAuthorizationRequestResolver(ClientRegistrationRepository clientRegistrationRepository,
            LoginRedirectPolicy redirectPolicy) {
        this.delegate = new DefaultOAuth2AuthorizationRequestResolver(clientRegistrationRepository,
                OAuth2AuthorizationRequestRedirectFilter.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI);
        this.redirectPolicy = redirectPolicy;
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
        return saveRedirect(request, delegate.resolve(request));
    }

    @Override
    public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
        return saveRedirect(request, delegate.resolve(request, clientRegistrationId));
    }

    private OAuth2AuthorizationRequest saveRedirect(HttpServletRequest request,
            OAuth2AuthorizationRequest authorizationRequest) {
        if (authorizationRequest != null) {
            // 저장 전에 한 번 검증: 허용 안 된 주소면 기본 주소로 바꿔서 저장.
            String target = redirectPolicy.resolve(request.getParameter(REDIRECT_PARAMETER));
            request.getSession().setAttribute(REDIRECT_SESSION_ATTRIBUTE, target);
        }
        return authorizationRequest;
    }

    // 꺼내면서 지운다(한 번만 사용). 꺼낼 때도 다시 검증.
    static String popSavedRedirect(HttpServletRequest request, LoginRedirectPolicy redirectPolicy) {
        var session = request.getSession(false);
        if (session == null) {
            return redirectPolicy.defaultTarget();
        }
        Object saved = session.getAttribute(REDIRECT_SESSION_ATTRIBUTE);
        session.removeAttribute(REDIRECT_SESSION_ATTRIBUTE);
        return saved instanceof String target ? redirectPolicy.resolve(target) : redirectPolicy.defaultTarget();
    }
}
