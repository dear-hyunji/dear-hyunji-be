package com.dearhyunji.auth.security;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.user.OAuth2User;

import com.dearhyunji.auth.domain.AuthProvider;

public final class LoginUser implements OAuth2User, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private static final List<GrantedAuthority> AUTHORITIES = List.of(new SimpleGrantedAuthority("ROLE_USER"));

    private final long accountId;
    private final AuthProvider provider;

    public LoginUser(long accountId, AuthProvider provider) {
        this.accountId = accountId;
        this.provider = provider;
    }

    public long accountId() {
        return accountId;
    }

    public AuthProvider provider() {
        return provider;
    }

    @Override
    public Map<String, Object> getAttributes() {
        return Map.of();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return AUTHORITIES;
    }

    @Override
    public String getName() {
        return Long.toString(accountId);
    }
}
