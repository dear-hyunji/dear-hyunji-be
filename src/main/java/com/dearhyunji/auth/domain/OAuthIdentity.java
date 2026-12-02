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
