CREATE TABLE wallets
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    guest_profile_id BIGINT      NOT NULL,
    paid_balance     BIGINT      NOT NULL DEFAULT 0,
    bonus_balance    BIGINT      NOT NULL DEFAULT 0,
    created_at       DATETIME(6) NOT NULL,
    updated_at       DATETIME(6) NOT NULL,
    CONSTRAINT pk_wallets PRIMARY KEY (id),
    CONSTRAINT uk_wallets_guest_profile UNIQUE (guest_profile_id),
    CONSTRAINT fk_wallets_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT chk_wallets_paid_balance CHECK (paid_balance >= 0),
    CONSTRAINT chk_wallets_bonus_balance CHECK (bonus_balance >= 0)
);

CREATE TABLE wallet_ledger_entries
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    wallet_id           BIGINT      NOT NULL,
    kind                VARCHAR(20) NOT NULL,
    paid_delta          BIGINT      NOT NULL,
    bonus_delta         BIGINT      NOT NULL,
    paid_balance_after  BIGINT      NOT NULL,
    bonus_balance_after BIGINT      NOT NULL,
    payment_id          BIGINT      NULL,
    unlock_id           BIGINT      NULL,
    reversal_of_id      BIGINT      NULL,
    created_at          DATETIME(6) NOT NULL,
    CONSTRAINT pk_wallet_ledger_entries PRIMARY KEY (id),
    CONSTRAINT fk_wallet_ledger_entries_wallet FOREIGN KEY (wallet_id) REFERENCES wallets (id),
    CONSTRAINT fk_wallet_ledger_entries_reversal FOREIGN KEY (reversal_of_id) REFERENCES wallet_ledger_entries (id),
    CONSTRAINT uk_wallet_ledger_entries_reversal UNIQUE (reversal_of_id),
    CONSTRAINT uk_wallet_ledger_entries_payment_kind UNIQUE (payment_id, kind),
    CONSTRAINT chk_wallet_ledger_entries_kind
        CHECK (kind IN ('CHARGE', 'BONUS', 'UNLOCK_ALL', 'UNLOCK_SLOT', 'REVERSAL')),
    CONSTRAINT chk_wallet_ledger_entries_balance_after
        CHECK (paid_balance_after >= 0 AND bonus_balance_after >= 0),
    CONSTRAINT chk_wallet_ledger_entries_direction CHECK (
        (kind = 'CHARGE' AND paid_delta > 0 AND bonus_delta = 0)
        OR (kind = 'BONUS' AND paid_delta = 0 AND bonus_delta > 0)
        OR (kind IN ('UNLOCK_ALL', 'UNLOCK_SLOT') AND paid_delta <= 0 AND bonus_delta <= 0
            AND paid_delta + bonus_delta < 0)
        OR (kind = 'REVERSAL' AND paid_delta >= 0 AND bonus_delta >= 0
            AND paid_delta + bonus_delta > 0 AND reversal_of_id IS NOT NULL)
    )
);

CREATE INDEX idx_wallet_ledger_entries_wallet_created
    ON wallet_ledger_entries (wallet_id, created_at, id);
