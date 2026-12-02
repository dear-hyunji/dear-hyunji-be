package com.dearhyunji.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;

@Profile({"local", "test"})
@RestController
@RequestMapping("/api/auth")
public class MockLoginController {

    private static final String DEFAULT_MOCK_USER = "mock-user";

    private final AccountLinkService accountLinkService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
    private final CsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    public MockLoginController(AccountLinkService accountLinkService) {
        this.accountLinkService = accountLinkService;
    }

    // 문제: ResponseEntity.noContent()는 실행 중에만 204, springdoc이 못 읽어서 Swagger엔 200으로 표시됐다.
    // 수정: void + @ResponseStatus(NO_CONTENT)로 204를 선언, 실제 응답과 문서가 같은 값을 본다.
    @PostMapping("/{provider}/mock-login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mockLogin(@PathVariable String provider,
            @RequestParam(name = "user", defaultValue = DEFAULT_MOCK_USER) String user,
            HttpServletRequest request, HttpServletResponse response) {
        AuthProvider authProvider = AuthProvider.fromRegistrationId(provider)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        long accountId = accountLinkService.findOrCreateAccount(authProvider, "mock:" + user);
        LoginUser loginUser = new LoginUser(accountId, authProvider);

        request.getSession();
        request.changeSessionId();

        SecurityContext context = securityContextHolderStrategy.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                loginUser, null, loginUser.getAuthorities()));
        securityContextHolderStrategy.setContext(context);
        securityContextRepository.saveContext(context, request, response);
        // 실제 OAuth 로그인처럼 CSRF 토큰 비우기: 로그인 후 GET /api/csrf 재호출 필요.
        csrfTokenRepository.saveToken(null, request, response);
    }
}
