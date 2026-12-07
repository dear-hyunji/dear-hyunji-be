CREATE TABLE charge_packages
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    stamps        BIGINT      NOT NULL,
    bonus_stamps  BIGINT      NOT NULL DEFAULT 0,
    price_won     BIGINT      NOT NULL,
    active        BOOLEAN     NOT NULL DEFAULT TRUE,
    display_order INT         NOT NULL DEFAULT 0,
    created_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_charge_packages PRIMARY KEY (id),
    CONSTRAINT chk_charge_packages_stamps CHECK (stamps > 0),
    CONSTRAINT chk_charge_packages_bonus_stamps CHECK (bonus_stamps >= 0),
    CONSTRAINT chk_charge_packages_price_won CHECK (price_won = stamps * 100)
);

CREATE INDEX idx_charge_packages_active_order
    ON charge_packages (active, display_order, id);

INSERT INTO charge_packages (stamps, bonus_stamps, price_won, active, display_order)
VALUES
    (30, 0, 3000, TRUE, 1),
    (50, 0, 5000, TRUE, 2),
    (100, 10, 10000, TRUE, 3),
    (300, 60, 30000, TRUE, 4);

CREATE TABLE payments
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    guest_profile_id  BIGINT       NOT NULL,
    charge_package_id BIGINT       NOT NULL,
    idempotency_key   VARCHAR(100) NOT NULL,
    request_hash      VARCHAR(64)  NOT NULL,
    amount_won        BIGINT       NOT NULL,
    stamps            BIGINT       NOT NULL,
    bonus_stamps      BIGINT       NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    pg_payment_key    VARCHAR(200) NULL,
    confirmed_at      DATETIME(6)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT fk_payments_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_payments_charge_package FOREIGN KEY (charge_package_id) REFERENCES charge_packages (id),
    CONSTRAINT uk_payments_guest_idempotency_key UNIQUE (guest_profile_id, idempotency_key),
    CONSTRAINT uk_payments_pg_payment_key UNIQUE (pg_payment_key),
    CONSTRAINT chk_payments_status CHECK (status IN ('REQUESTED', 'UNKNOWN', 'CONFIRMED', 'FAILED')),
    CONSTRAINT chk_payments_amounts CHECK (amount_won > 0 AND stamps > 0 AND bonus_stamps >= 0),
    CONSTRAINT chk_payments_confirmed CHECK (
        (status = 'CONFIRMED' AND pg_payment_key IS NOT NULL AND confirmed_at IS NOT NULL)
        OR (status <> 'CONFIRMED' AND confirmed_at IS NULL)
    )
);

ALTER TABLE wallet_ledger_entries
    ADD CONSTRAINT fk_wallet_ledger_entries_payment FOREIGN KEY (payment_id) REFERENCES payments (id);
