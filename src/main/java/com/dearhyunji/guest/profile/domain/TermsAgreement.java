package com.dearhyunji.guest.profile.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 약관 동의 이력. 덧붙이기만 하고 수정·삭제 안 한다(나중에 '언제 어떤 버전에 동의했나' 증명용).
// 같은 계정·같은 약관·같은 버전 중복 동의는 UNIQUE로 막는다.
@Entity
@Table(
        name = "terms_agreements",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_terms_agreements_account_terms_version",
                columnNames = {"account_id", "terms_type", "terms_version"}))
public class TermsAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "terms_type", nullable = false, updatable = false, length = 30)
    private TermsType termsType;

    @Column(name = "terms_version", nullable = false, updatable = false, length = 20)
    private String termsVersion;

    @Column(name = "agreed_at", nullable = false, updatable = false)
    private LocalDateTime agreedAt;

    protected TermsAgreement() {
    }

    private TermsAgreement(Long accountId, TermsType termsType, String termsVersion, LocalDateTime agreedAt) {
        this.accountId = accountId;
        this.termsType = termsType;
        this.termsVersion = termsVersion;
        this.agreedAt = agreedAt;
    }

    public static TermsAgreement agree(Long accountId, TermsType termsType, LocalDateTime now) {
        return new TermsAgreement(accountId, termsType, TermsType.CURRENT_VERSION, now);
    }

    public Long getId() {
        return id;
    }

    public Long getAccountId() {
        return accountId;
    }

    public TermsType getTermsType() {
        return termsType;
    }

    public String getTermsVersion() {
        return termsVersion;
    }

    public LocalDateTime getAgreedAt() {
        return agreedAt;
    }
}
