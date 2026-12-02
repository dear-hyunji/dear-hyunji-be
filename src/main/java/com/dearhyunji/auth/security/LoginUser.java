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

// 세션에 저장되는 로그인 사용자. accountId랑 제공자만 들고 있다.
// Serializable: 세션에 저장되니까 필요.
public final class LoginUser implements OAuth2User, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    // 권한은 ROLE_USER 하나. Guest·Planner 구분은 권한이 아니라 프로필 존재 여부로.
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
    // 제공자 원본 정보(이메일·이름 등)는 안 들고 다닌다.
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
