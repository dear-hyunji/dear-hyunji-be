CREATE TABLE planner_profiles
(
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    account_id        BIGINT      NOT NULL,
    region_id         BIGINT      NOT NULL,
    onboarded_at      DATETIME(6) NOT NULL,
    region_changed_at DATETIME(6) NOT NULL,
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    CONSTRAINT pk_planner_profiles PRIMARY KEY (id),
    CONSTRAINT uk_planner_profiles_account UNIQUE (account_id),
    CONSTRAINT fk_planner_profiles_account FOREIGN KEY (account_id) REFERENCES accounts (id),
    CONSTRAINT fk_planner_profiles_region FOREIGN KEY (region_id) REFERENCES regions (id)
);

CREATE INDEX idx_planner_profiles_region
    ON planner_profiles (region_id, id);
