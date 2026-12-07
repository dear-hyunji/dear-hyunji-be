CREATE TABLE place_library_items
(
    id                      BIGINT         NOT NULL AUTO_INCREMENT,
    planner_id              BIGINT         NOT NULL,
    kakao_place_id          VARCHAR(50)    NOT NULL,
    name                    VARCHAR(200)   NOT NULL,
    category                VARCHAR(30)    NOT NULL,
    kakao_category_name     VARCHAR(255)   NOT NULL,
    phone                   VARCHAR(30)    NULL,
    address_name            VARCHAR(255)   NOT NULL,
    road_address_name       VARCHAR(255)   NULL,
    longitude               DECIMAL(11, 8) NOT NULL,
    latitude                DECIMAL(10, 8) NOT NULL,
    place_url               VARCHAR(500)   NOT NULL,
    memo                    VARCHAR(1000)  NOT NULL,
    status                  VARCHAR(30)    NOT NULL DEFAULT 'OPEN',
    verification_status     VARCHAR(30)    NOT NULL DEFAULT 'KAKAO_ONLY',
    public_data_source      VARCHAR(50)    NULL,
    public_data_id          VARCHAR(100)   NULL,
    public_data_checked_at  DATETIME(6)    NULL,
    closed_days_source      VARCHAR(30)    NOT NULL DEFAULT 'UNCONFIRMED',
    closed_days_checked_at  DATETIME(6)    NULL,
    kakao_refreshed_at      DATETIME(6)    NOT NULL,
    archived_at             DATETIME(6)    NULL,
    created_at              DATETIME(6)    NOT NULL,
    updated_at              DATETIME(6)    NOT NULL,
    version                 BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT pk_place_library_items PRIMARY KEY (id),
    CONSTRAINT fk_place_library_items_planner
        FOREIGN KEY (planner_id) REFERENCES planner_profiles (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uk_place_library_items_planner_kakao UNIQUE (planner_id, kakao_place_id),
    CONSTRAINT chk_place_library_items_category CHECK (
        category IN ('RESTAURANT', 'CAFE', 'ACCOMMODATION', 'ATTRACTION', 'ACTIVITY', 'SHOPPING')
    ),
    CONSTRAINT chk_place_library_items_status CHECK (
        status IN ('OPEN', 'SUSPECT_CLOSED', 'CLOSED')
    ),
    CONSTRAINT chk_place_library_items_verification CHECK (
        verification_status IN ('KAKAO_ONLY', 'PUBLIC_DATA_VERIFIED')
    ),
    CONSTRAINT chk_place_library_items_closed_source CHECK (
        closed_days_source IN ('UNCONFIRMED', 'PLANNER_CONFIRMED')
    ),
    CONSTRAINT chk_place_library_items_closed_check CHECK (
        (closed_days_source = 'UNCONFIRMED' AND closed_days_checked_at IS NULL)
        OR (closed_days_source = 'PLANNER_CONFIRMED' AND closed_days_checked_at IS NOT NULL)
    ),
    CONSTRAINT chk_place_library_items_coordinates CHECK (
        latitude BETWEEN -90 AND 90 AND longitude BETWEEN -180 AND 180
    ),
    CONSTRAINT chk_place_library_items_version CHECK (version >= 0)
);

CREATE INDEX idx_place_library_items_planner_category
    ON place_library_items (planner_id, archived_at, category, id);

CREATE INDEX idx_place_library_items_planner_status
    ON place_library_items (planner_id, archived_at, status, id);

CREATE INDEX idx_place_library_items_status_public_check
    ON place_library_items (status, public_data_checked_at, id);

CREATE TABLE place_library_closed_days
(
    place_library_item_id BIGINT      NOT NULL,
    day_of_week           VARCHAR(10) NOT NULL,
    CONSTRAINT pk_place_library_closed_days PRIMARY KEY (place_library_item_id, day_of_week),
    CONSTRAINT fk_place_library_closed_days_item
        FOREIGN KEY (place_library_item_id) REFERENCES place_library_items (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_place_library_closed_days_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')
    )
);
