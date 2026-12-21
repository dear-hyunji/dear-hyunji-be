package com.dearhyunji.auth.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 어떤 제공자의 어떤 계정이 우리 Account인지 연결하는 행.
// 이메일이 아니라 (provider, provider_id)로 구분 → 이메일 같아도 자동 병합 안 함.
@Entity
@Table(
        name = "oauth_identities",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_oauth_identities_provider",
                columnNames = {"provider", "provider_id"}))
public class OAuthIdentity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false, updatable = false)
    private Account account;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, updatable = false, length = 20)
    private AuthProvider provider;

    @Column(name = "provider_id", nullable = false, updatable = false, length = 100)
    private String providerId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected OAuthIdentity() {
    }

    private OAuthIdentity(Account account, AuthProvider provider, String providerId, LocalDateTime now) {
        this.account = account;
        this.provider = provider;
        this.providerId = providerId;
        this.createdAt = now;
    }

    // 첫 로그인 때 한 번 만들고, 이후엔 바뀌지 않는다(updatable = false).
    public static OAuthIdentity link(Account account, AuthProvider provider, String providerId, LocalDateTime now) {
        return new OAuthIdentity(account, provider, providerId, now);
    }

    public Long getId() {
        return id;
    }

    public Account getAccount() {
        return account;
    }

    public AuthProvider getProvider() {
        return provider;
    }

    public String getProviderId() {
        return providerId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
