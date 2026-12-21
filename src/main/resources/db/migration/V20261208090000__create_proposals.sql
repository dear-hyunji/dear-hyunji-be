-- 제안서. 의뢰서 권역 한 줄에 플래너 한 명은 제안서 하나(states.md 2장).
-- draft_content는 플래너가 작업 중인 내용(JSON)이고, 게스트에게 보이는 제출본은 proposal_slots에만 있다.
CREATE TABLE proposals
(
    id                     BIGINT      NOT NULL AUTO_INCREMENT,
    planner_id             BIGINT      NOT NULL,
    trip_request_id        BIGINT      NOT NULL,
    trip_request_region_id BIGINT      NOT NULL,
    region_id              BIGINT      NOT NULL,
    status                 VARCHAR(20) NOT NULL,
    full_price             INT         NOT NULL DEFAULT 0,
    draft_content          LONGTEXT    NOT NULL,
    first_submitted_at     DATETIME(6) NULL,
    submitted_at           DATETIME(6) NULL,
    locked_at              DATETIME(6) NULL,
    created_at             DATETIME(6) NOT NULL,
    updated_at             DATETIME(6) NOT NULL,
    CONSTRAINT pk_proposals PRIMARY KEY (id),
    CONSTRAINT fk_proposals_planner
        FOREIGN KEY (planner_id) REFERENCES planner_profiles (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_proposals_trip_request
        FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_proposals_trip_request_region
        FOREIGN KEY (trip_request_region_id) REFERENCES trip_request_regions (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_proposals_region
        FOREIGN KEY (region_id) REFERENCES regions (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uk_proposals_region_row_planner UNIQUE (trip_request_region_id, planner_id),
    CONSTRAINT chk_proposals_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'LOCKED', 'EXPIRED')),
    CONSTRAINT chk_proposals_full_price CHECK (full_price >= 0),
    CONSTRAINT chk_proposals_submitted CHECK (
        (status = 'DRAFT' AND submitted_at IS NULL AND first_submitted_at IS NULL)
        OR (status <> 'DRAFT' AND submitted_at IS NOT NULL AND first_submitted_at IS NOT NULL)
    )
);

CREATE INDEX idx_proposals_planner_status
    ON proposals (planner_id, status, id);

CREATE INDEX idx_proposals_trip_request_status
    ON proposals (trip_request_id, status);

-- 제출 당시 장소 snapshot. 다시 제출하면 행을 통째로 바꾸며, 열람(LOCKED) 이후에는 바뀌지 않는다.
CREATE TABLE proposal_slots
(
    id                     BIGINT         NOT NULL AUTO_INCREMENT,
    proposal_id            BIGINT         NOT NULL,
    day_no                 INT            NOT NULL,
    visit_date             DATE           NOT NULL,
    sort_order             INT            NOT NULL,
    source                 VARCHAR(20)    NOT NULL,
    library_place_id       BIGINT         NULL,
    kakao_place_id         VARCHAR(50)    NOT NULL,
    name                   VARCHAR(200)   NOT NULL,
    category               VARCHAR(30)    NOT NULL,
    phone                  VARCHAR(30)    NULL,
    address_name           VARCHAR(255)   NOT NULL,
    road_address_name      VARCHAR(255)   NULL,
    longitude              DECIMAL(11, 8) NOT NULL,
    latitude               DECIMAL(10, 8) NOT NULL,
    place_url              VARCHAR(500)   NOT NULL,
    closed_days_mask       INT            NOT NULL DEFAULT 0,
    closed_days_source     VARCHAR(30)    NOT NULL,
    closed_days_checked_at DATETIME(6)    NULL,
    visit_time             VARCHAR(5)     NOT NULL,
    meal                   VARCHAR(10)    NULL,
    note                   VARCHAR(500)   NOT NULL,
    blind                  BOOLEAN        NOT NULL,
    owner_recommended      BOOLEAN        NOT NULL,
    price                  INT            NOT NULL,
    hint                   VARCHAR(100)   NOT NULL,
    response               VARCHAR(500)   NOT NULL,
    created_at             DATETIME(6)    NOT NULL,
    CONSTRAINT pk_proposal_slots PRIMARY KEY (id),
    CONSTRAINT fk_proposal_slots_proposal
        FOREIGN KEY (proposal_id) REFERENCES proposals (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_proposal_slots_library_place
        FOREIGN KEY (library_place_id) REFERENCES place_library_items (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uk_proposal_slots_order UNIQUE (proposal_id, day_no, sort_order),
    CONSTRAINT chk_proposal_slots_source CHECK (
        (source = 'LIBRARY' AND library_place_id IS NOT NULL)
        OR (source = 'KAKAO_DIRECT' AND library_place_id IS NULL)
    ),
    CONSTRAINT chk_proposal_slots_category CHECK (
        category IN ('RESTAURANT', 'CAFE', 'ACCOMMODATION', 'ATTRACTION', 'ACTIVITY', 'SHOPPING')
    ),
    CONSTRAINT chk_proposal_slots_closed_mask CHECK (closed_days_mask BETWEEN 0 AND 127),
    CONSTRAINT chk_proposal_slots_closed_source CHECK (
        closed_days_source IN ('UNCONFIRMED', 'PLANNER_CONFIRMED')
    ),
    CONSTRAINT chk_proposal_slots_day CHECK (day_no >= 1 AND sort_order >= 1),
    CONSTRAINT chk_proposal_slots_price CHECK (
        price BETWEEN 0 AND 10 AND (blind OR price = 0)
    )
);
