CREATE TABLE reviews
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    guest_profile_id BIGINT       NOT NULL,
    proposal_id      BIGINT       NOT NULL,
    planner_id       BIGINT       NOT NULL,
    trip_request_id  BIGINT       NOT NULL,
    score            INT          NOT NULL,
    text             VARCHAR(200) NOT NULL,
    score_month      DATE         NULL,
    created_at       DATETIME(6)  NOT NULL,
    CONSTRAINT pk_reviews PRIMARY KEY (id),
    CONSTRAINT fk_reviews_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_reviews_proposal FOREIGN KEY (proposal_id) REFERENCES proposals (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_reviews_planner FOREIGN KEY (planner_id) REFERENCES planner_profiles (id),
    CONSTRAINT fk_reviews_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT uk_reviews_guest_proposal UNIQUE (guest_profile_id, proposal_id),
    CONSTRAINT uk_reviews_guest_planner_month UNIQUE (guest_profile_id, planner_id, score_month),
    CONSTRAINT chk_reviews_score CHECK (score BETWEEN 0 AND 100 AND MOD(score, 5) = 0)
);

CREATE INDEX idx_reviews_planner_created
    ON reviews (planner_id, created_at, id);
