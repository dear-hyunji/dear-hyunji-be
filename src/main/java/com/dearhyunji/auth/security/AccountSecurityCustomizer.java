package com.dearhyunji.auth.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.stereotype.Component;

import com.dearhyunji.auth.repository.AccountRepository;
import com.dearhyunji.common.security.ApiSecurityCustomizer;

@Component
public class AccountSecurityCustomizer implements ApiSecurityCustomizer {

    private final AccountRepository accountRepository;

    public AccountSecurityCustomizer(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Override
    public void customize(HttpSecurity http) {
        http.addFilterBefore(new WithdrawnAccountFilter(accountRepository), AuthorizationFilter.class);
    }
}
