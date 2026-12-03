CREATE TABLE trip_requests
(
    id                     BIGINT        NOT NULL AUTO_INCREMENT,
    guest_profile_id       BIGINT        NOT NULL,
    source_trip_request_id BIGINT        NULL,
    start_date             DATE          NOT NULL,
    end_date               DATE          NOT NULL,
    women                  INT           NOT NULL,
    men                    INT           NOT NULL,
    budget_per_person_won  INT           NOT NULL,
    notes                  VARCHAR(1000) NOT NULL,
    status                 VARCHAR(20)   NOT NULL,
    auto_close_at          DATETIME(6)   NOT NULL,
    closed_at              DATETIME(6)   NULL,
    created_at             DATETIME(6)   NOT NULL,
    updated_at             DATETIME(6)   NOT NULL,
    CONSTRAINT pk_trip_requests PRIMARY KEY (id),
    CONSTRAINT fk_trip_requests_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_trip_requests_source FOREIGN KEY (source_trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT chk_trip_requests_dates CHECK (start_date <= end_date),
    CONSTRAINT chk_trip_requests_party CHECK (women >= 0 AND men >= 0 AND women + men >= 1),
    CONSTRAINT chk_trip_requests_budget CHECK (budget_per_person_won >= 0),
    CONSTRAINT chk_trip_requests_status CHECK (status IN ('OPEN', 'CLOSED', 'TRAVELED', 'ENDED'))
);

CREATE INDEX idx_trip_requests_status_auto_close
    ON trip_requests (status, auto_close_at);

CREATE INDEX idx_trip_requests_guest_profile_created
    ON trip_requests (guest_profile_id, created_at, id);

CREATE TABLE trip_request_purposes
(
    trip_request_id BIGINT      NOT NULL,
    priority        INT         NOT NULL,
    purpose         VARCHAR(30) NOT NULL,
    CONSTRAINT pk_trip_request_purposes PRIMARY KEY (trip_request_id, priority),
    CONSTRAINT fk_trip_request_purposes_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT uk_trip_request_purposes_purpose UNIQUE (trip_request_id, purpose),
    CONSTRAINT chk_trip_request_purposes_priority CHECK (priority >= 1)
);

CREATE TABLE trip_request_excluded_transports
(
    trip_request_id BIGINT      NOT NULL,
    transport       VARCHAR(30) NOT NULL,
    CONSTRAINT pk_trip_request_excluded_transports PRIMARY KEY (trip_request_id, transport),
    CONSTRAINT fk_trip_request_excluded_transports_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id)
);

CREATE TABLE trip_request_regions
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    trip_request_id BIGINT      NOT NULL,
    region_id       BIGINT      NOT NULL,
    start_date      DATE        NOT NULL,
    end_date        DATE        NOT NULL,
    visit_order     INT         NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    CONSTRAINT pk_trip_request_regions PRIMARY KEY (id),
    CONSTRAINT fk_trip_request_regions_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT fk_trip_request_regions_region FOREIGN KEY (region_id) REFERENCES regions (id),
    CONSTRAINT uk_trip_request_regions_order UNIQUE (trip_request_id, visit_order),
    CONSTRAINT uk_trip_request_regions_region UNIQUE (trip_request_id, region_id),
    CONSTRAINT chk_trip_request_regions_dates CHECK (start_date <= end_date),
    CONSTRAINT chk_trip_request_regions_order CHECK (visit_order BETWEEN 1 AND 3)
);

CREATE INDEX idx_trip_request_regions_region
    ON trip_request_regions (region_id, trip_request_id);
