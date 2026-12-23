-- 내 일정 동선 최적화 차감(ROUTE_OPTIMIZE). 일정(의뢰서)당 AI가 순서를 짠 3번까지 무료, 그 뒤 1번에 1도장.
ALTER TABLE wallet_ledger_entries
    DROP CONSTRAINT chk_wallet_ledger_entries_kind;
ALTER TABLE wallet_ledger_entries
    ADD CONSTRAINT chk_wallet_ledger_entries_kind
        CHECK (kind IN ('CHARGE', 'BONUS', 'UNLOCK_ALL', 'UNLOCK_SLOT', 'ROUTE_OPTIMIZE', 'REVERSAL'));
ALTER TABLE wallet_ledger_entries
    DROP CONSTRAINT chk_wallet_ledger_entries_direction;
ALTER TABLE wallet_ledger_entries
    ADD CONSTRAINT chk_wallet_ledger_entries_direction CHECK (
        (kind = 'CHARGE' AND paid_delta > 0 AND bonus_delta = 0)
        OR (kind = 'BONUS' AND paid_delta = 0 AND bonus_delta > 0)
        OR (kind IN ('UNLOCK_ALL', 'UNLOCK_SLOT', 'ROUTE_OPTIMIZE') AND paid_delta <= 0 AND bonus_delta <= 0
            AND paid_delta + bonus_delta < 0)
        OR (kind = 'REVERSAL' AND paid_delta >= 0 AND bonus_delta >= 0
            AND paid_delta + bonus_delta > 0 AND reversal_of_id IS NOT NULL)
    );

-- AI가 순서를 짠 동선 최적화 한 번. 무료 횟수를 세고, 같은 Idempotency-Key로 다시 오면 저장한 응답을 그대로 돌려준다.
-- AI를 못 써서 가까운 곳부터 정렬한 경우·같은 입력 캐시·칸 2개 미만은 남기지 않는다(세지도 차감하지도 않음).
CREATE TABLE my_plan_optimize_uses
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    guest_profile_id BIGINT       NOT NULL,
    trip_request_id  BIGINT       NOT NULL,
    idempotency_key  VARCHAR(100) NOT NULL,
    request_hash     VARCHAR(64)  NOT NULL,
    stamps           INT          NOT NULL,
    ledger_entry_id  BIGINT       NULL,
    response_json    TEXT         NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    CONSTRAINT pk_my_plan_optimize_uses PRIMARY KEY (id),
    CONSTRAINT fk_my_plan_optimize_uses_guest FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_my_plan_optimize_uses_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT fk_my_plan_optimize_uses_ledger FOREIGN KEY (ledger_entry_id) REFERENCES wallet_ledger_entries (id),
    CONSTRAINT uk_my_plan_optimize_uses_guest_key UNIQUE (guest_profile_id, idempotency_key),
    CONSTRAINT uk_my_plan_optimize_uses_ledger UNIQUE (ledger_entry_id),
    CONSTRAINT chk_my_plan_optimize_uses_stamps CHECK (
        (stamps = 0 AND ledger_entry_id IS NULL) OR (stamps > 0 AND ledger_entry_id IS NOT NULL))
);

CREATE INDEX idx_my_plan_optimize_uses_guest_trip
    ON my_plan_optimize_uses (guest_profile_id, trip_request_id);
