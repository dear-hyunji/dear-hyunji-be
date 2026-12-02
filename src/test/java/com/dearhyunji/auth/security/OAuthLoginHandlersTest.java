package com.dearhyunji.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

class OAuthLoginHandlersTest {

    private final LoginRedirectPolicy policy = new LoginRedirectPolicy(
            new LoginRedirectProperties(List.of("http://localhost:5173", "http://localhost:5174")));

    @Test
    void successRedirectsToSavedTargetOnce() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession().setAttribute(
                RedirectSavingAuthorizationRequestResolver.REDIRECT_SESSION_ATTRIBUTE, "http://localhost:5174/feed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new OAuthLoginSuccessHandler(policy).onAuthenticationSuccess(
                request, response, new TestingAuthenticationToken("u", null));

        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5174/feed");
        assertThat(request.getSession().getAttribute(
                RedirectSavingAuthorizationRequestResolver.REDIRECT_SESSION_ATTRIBUTE)).isNull();
    }

    @Test
    void successWithoutSavedTargetGoesToDefault() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new OAuthLoginSuccessHandler(policy).onAuthenticationSuccess(
                new MockHttpServletRequest(), response, new TestingAuthenticationToken("u", null));

        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/");
    }

    @Test
    void stateErrorRedirectsWithStateCode() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession().setAttribute(
                RedirectSavingAuthorizationRequestResolver.REDIRECT_SESSION_ATTRIBUTE, "http://localhost:5174/feed");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new OAuthLoginFailureHandler(policy).onAuthenticationFailure(request, response,
                new OAuth2AuthenticationException(new OAuth2Error("authorization_request_not_found")));

        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5174/login?error=OAUTH_STATE_INVALID");
    }

    @Test
    void otherErrorsRedirectWithGenericCode() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new OAuthLoginFailureHandler(policy).onAuthenticationFailure(new MockHttpServletRequest(), response,
                new OAuth2AuthenticationException(new OAuth2Error("access_denied")));

        assertThat(response.getRedirectedUrl()).isEqualTo("http://localhost:5173/login?error=OAUTH_LOGIN_FAILED");
    }
}
