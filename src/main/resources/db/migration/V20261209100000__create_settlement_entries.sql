-- 정산 원천(열람·되돌림 원장 행) 한 건당 한 행. source_entry_id UNIQUE로 같은 원천을 다시 읽어도 한 번만 정산한다.
-- 금액은 열람 시점 스냅샷(요금제·수수료율)으로 계산해 저장하므로 이후 요금제가 바뀌어도 과거 정산은 그대로다.
CREATE TABLE settlement_entries
(
    id                          BIGINT      NOT NULL AUTO_INCREMENT,
    planner_id                  BIGINT      NOT NULL,
    source_entry_id             BIGINT      NOT NULL,
    unlock_id                   BIGINT      NOT NULL,
    entry_type                  VARCHAR(20) NOT NULL,
    reversal_of_source_entry_id BIGINT      NULL,
    settlement_date             DATE        NOT NULL,
    settlement_month            VARCHAR(7)  NOT NULL,
    occurred_at                 DATETIME(6) NOT NULL,
    paid_spent                  BIGINT      NOT NULL,
    bonus_spent                 BIGINT      NOT NULL,
    gross_revenue_won           BIGINT      NOT NULL,
    plan_at_unlock              VARCHAR(20) NOT NULL,
    fee_rate_bps                INT         NOT NULL,
    fee_won                     BIGINT      NOT NULL,
    payout_won                  BIGINT      NOT NULL,
    created_at                  DATETIME(6) NOT NULL,
    CONSTRAINT pk_settlement_entries PRIMARY KEY (id),
    CONSTRAINT fk_settlement_entries_planner FOREIGN KEY (planner_id) REFERENCES planner_profiles (id),
    CONSTRAINT uk_settlement_entries_source UNIQUE (source_entry_id),
    CONSTRAINT chk_settlement_entries_type CHECK (entry_type IN ('UNLOCK', 'REVERSAL')),
    CONSTRAINT chk_settlement_entries_plan CHECK (plan_at_unlock IN ('BASIC', 'TRIAL', 'PREMIUM')),
    CONSTRAINT chk_settlement_entries_fee_rate CHECK (fee_rate_bps BETWEEN 0 AND 10000),
    CONSTRAINT chk_settlement_entries_amounts CHECK (gross_revenue_won = fee_won + payout_won),
    CONSTRAINT chk_settlement_entries_sign CHECK (
        (entry_type = 'UNLOCK' AND gross_revenue_won > 0 AND fee_won >= 0 AND reversal_of_source_entry_id IS NULL)
        OR (entry_type = 'REVERSAL' AND gross_revenue_won < 0 AND fee_won <= 0
            AND reversal_of_source_entry_id IS NOT NULL)
    )
);

CREATE INDEX idx_settlement_entries_planner_month
    ON settlement_entries (planner_id, settlement_month, settlement_date);
