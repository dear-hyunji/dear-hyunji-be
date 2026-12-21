CREATE TABLE guest_profiles
(
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    account_id        BIGINT      NOT NULL,
    nickname          VARCHAR(12) NOT NULL,
    region_id         BIGINT      NOT NULL,
    region_changed_at DATETIME(6) NOT NULL,
    marketing_agreed  BOOLEAN     NOT NULL,
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    CONSTRAINT pk_guest_profiles PRIMARY KEY (id),
    CONSTRAINT uk_guest_profiles_account UNIQUE (account_id),
    CONSTRAINT fk_guest_profiles_account FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT fk_guest_profiles_region FOREIGN KEY (region_id) REFERENCES regions (id)
);

CREATE INDEX idx_guest_profiles_region
    ON guest_profiles (region_id);

CREATE TABLE terms_agreements
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    account_id    BIGINT      NOT NULL,
    terms_type    VARCHAR(30) NOT NULL,
    terms_version VARCHAR(20) NOT NULL,
    agreed_at     DATETIME(6) NOT NULL,
    CONSTRAINT pk_terms_agreements PRIMARY KEY (id),
    CONSTRAINT uk_terms_agreements_account_terms_version UNIQUE (account_id, terms_type, terms_version),
    CONSTRAINT fk_terms_agreements_account FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT chk_terms_agreements_type
        CHECK (terms_type IN ('AGE_OVER_14', 'SERVICE_TERMS', 'PRIVACY_POLICY', 'MARKETING'))
);
