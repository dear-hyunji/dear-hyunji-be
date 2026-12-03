CREATE TABLE subscription_products
(
    plan_type         VARCHAR(20) NOT NULL,
    monthly_price_won BIGINT      NOT NULL,
    active            BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    CONSTRAINT pk_subscription_products PRIMARY KEY (plan_type),
    CONSTRAINT chk_subscription_products_plan CHECK (plan_type IN ('PREMIUM')),
    CONSTRAINT chk_subscription_products_price CHECK (monthly_price_won > 0)
);

INSERT INTO subscription_products (plan_type, monthly_price_won, active, created_at, updated_at)
VALUES ('PREMIUM', 9900, TRUE, CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6));

CREATE TABLE trial_usages
(
    subject_key CHAR(64)    NOT NULL,
    used_at     DATETIME(6) NOT NULL,
    CONSTRAINT pk_trial_usages PRIMARY KEY (subject_key)
);

CREATE TABLE planner_subscriptions
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    planner_id      BIGINT      NOT NULL,
    plan_type       VARCHAR(20) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    period_start_at DATETIME(6) NOT NULL,
    period_end_at   DATETIME(6) NOT NULL,
    auto_renew      BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    CONSTRAINT pk_planner_subscriptions PRIMARY KEY (id),
    CONSTRAINT uk_planner_subscriptions_planner UNIQUE (planner_id),
    CONSTRAINT fk_planner_subscriptions_planner FOREIGN KEY (planner_id) REFERENCES planner_profiles (id),
    CONSTRAINT chk_planner_subscriptions_plan CHECK (plan_type IN ('TRIAL', 'PREMIUM')),
    CONSTRAINT chk_planner_subscriptions_status CHECK (status IN ('TRIAL', 'ACTIVE', 'CANCELED', 'EXPIRED')),
    CONSTRAINT chk_planner_subscriptions_period CHECK (period_start_at < period_end_at)
);

CREATE INDEX idx_planner_subscriptions_period_end
    ON planner_subscriptions (status, period_end_at, id);
