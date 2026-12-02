package com.dearhyunji.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.profile.dto.MeResponse;
import com.dearhyunji.guest.profile.service.MeQueryService;

@Profile({"local", "test"})
@RestController
@RequestMapping("/api/auth")
public class MockLoginController {

    private static final String DEFAULT_MOCK_USER = "mock-user";

    private final AccountLinkService accountLinkService;
    private final MeQueryService meQueryService;
    private final SecurityContextRepository securityContextRepository = new HttpSessionSecurityContextRepository();
    private final SecurityContextHolderStrategy securityContextHolderStrategy =
            SecurityContextHolder.getContextHolderStrategy();

    public MockLoginController(AccountLinkService accountLinkService, MeQueryService meQueryService) {
        this.accountLinkService = accountLinkService;
        this.meQueryService = meQueryService;
    }

    @PostMapping("/{provider}/mock-login")
    MeResponse mockLogin(@PathVariable String provider,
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
        return meQueryService.me(accountId);
    }
}
