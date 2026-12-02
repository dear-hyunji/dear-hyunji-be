package com.dearhyunji.auth.security;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

@Component
public class OAuthLoginFailureHandler implements AuthenticationFailureHandler {

    static final String OAUTH_STATE_INVALID = "OAUTH_STATE_INVALID";
    static final String OAUTH_LOGIN_FAILED = "OAUTH_LOGIN_FAILED";

    private static final Set<String> STATE_ERRORS = Set.of("authorization_request_not_found", "invalid_state_parameter");

    private final LoginRedirectPolicy redirectPolicy;

    public OAuthLoginFailureHandler(LoginRedirectPolicy redirectPolicy) {
        this.redirectPolicy = redirectPolicy;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) throws IOException {
        String target = RedirectSavingAuthorizationRequestResolver.popSavedRedirect(request, redirectPolicy);
        response.sendRedirect(redirectPolicy.loginErrorTarget(target, errorCode(exception)));
    }

    static String errorCode(AuthenticationException exception) {
        if (exception instanceof OAuth2AuthenticationException oauth2Exception
                && STATE_ERRORS.contains(oauth2Exception.getError().getErrorCode())) {
            return OAUTH_STATE_INVALID;
        }
        return OAUTH_LOGIN_FAILED;
    }
}
