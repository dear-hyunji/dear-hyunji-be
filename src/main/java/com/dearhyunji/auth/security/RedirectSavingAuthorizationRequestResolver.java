package com.dearhyunji.auth.security;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;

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
            String target = redirectPolicy.resolve(request.getParameter(REDIRECT_PARAMETER));
            request.getSession().setAttribute(REDIRECT_SESSION_ATTRIBUTE, target);
        }
        return authorizationRequest;
    }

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
