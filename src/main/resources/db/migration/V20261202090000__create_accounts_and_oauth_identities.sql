CREATE TABLE accounts
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT pk_accounts PRIMARY KEY (id)
);

CREATE TABLE oauth_identities
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    account_id  BIGINT       NOT NULL,
    provider    VARCHAR(20)  NOT NULL,
    provider_id VARCHAR(100) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_oauth_identities PRIMARY KEY (id),
    CONSTRAINT uk_oauth_identities_provider UNIQUE (provider, provider_id),
    CONSTRAINT fk_oauth_identities_account FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT chk_oauth_identities_provider CHECK (provider IN ('GOOGLE', 'NAVER'))
);

CREATE INDEX idx_oauth_identities_account
    ON oauth_identities (account_id);
