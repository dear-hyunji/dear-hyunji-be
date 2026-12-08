CREATE TABLE unlocks
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    guest_profile_id BIGINT       NOT NULL,
    proposal_id      BIGINT       NOT NULL,
    proposal_slot_id BIGINT       NULL,
    full_proposal_id BIGINT       NULL,
    scope            VARCHAR(10)  NOT NULL,
    planner_id       BIGINT       NOT NULL,
    trip_request_id  BIGINT       NOT NULL,
    price_snapshot   BIGINT       NOT NULL,
    plan_at_unlock   VARCHAR(20)  NOT NULL,
    fee_rate_bps     INT          NOT NULL,
    ledger_entry_id  BIGINT       NULL,
    balance_after    BIGINT       NOT NULL,
    idempotency_key  VARCHAR(100) NOT NULL,
    request_hash     VARCHAR(64)  NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    CONSTRAINT pk_unlocks PRIMARY KEY (id),
    CONSTRAINT fk_unlocks_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_unlocks_proposal FOREIGN KEY (proposal_id) REFERENCES proposals (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_unlocks_proposal_slot FOREIGN KEY (proposal_slot_id) REFERENCES proposal_slots (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_unlocks_planner FOREIGN KEY (planner_id) REFERENCES planner_profiles (id),
    CONSTRAINT fk_unlocks_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT fk_unlocks_ledger_entry FOREIGN KEY (ledger_entry_id) REFERENCES wallet_ledger_entries (id),
    CONSTRAINT uk_unlocks_guest_idempotency_key UNIQUE (guest_profile_id, idempotency_key),
    CONSTRAINT uk_unlocks_guest_full_proposal UNIQUE (guest_profile_id, full_proposal_id),
    CONSTRAINT uk_unlocks_guest_slot UNIQUE (guest_profile_id, proposal_slot_id),
    CONSTRAINT uk_unlocks_ledger_entry UNIQUE (ledger_entry_id),
    CONSTRAINT chk_unlocks_scope CHECK (
        (scope = 'ALL' AND full_proposal_id = proposal_id AND proposal_slot_id IS NULL)
        OR (scope = 'SLOT' AND full_proposal_id IS NULL AND proposal_slot_id IS NOT NULL)
    ),
    CONSTRAINT chk_unlocks_price CHECK (price_snapshot >= 0),
    CONSTRAINT chk_unlocks_fee_rate CHECK (fee_rate_bps BETWEEN 0 AND 10000),
    CONSTRAINT chk_unlocks_ledger CHECK (
        (price_snapshot = 0 AND ledger_entry_id IS NULL) OR price_snapshot > 0
    )
);

CREATE INDEX idx_unlocks_guest_proposal
    ON unlocks (guest_profile_id, proposal_id);

CREATE INDEX idx_unlocks_planner_created
    ON unlocks (planner_id, created_at, id);
