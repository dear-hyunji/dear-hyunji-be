CREATE TABLE my_plans
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    guest_profile_id BIGINT      NOT NULL,
    trip_request_id  BIGINT      NOT NULL,
    created_at       DATETIME(6) NOT NULL,
    updated_at       DATETIME(6) NOT NULL,
    CONSTRAINT pk_my_plans PRIMARY KEY (id),
    CONSTRAINT fk_my_plans_guest_profile FOREIGN KEY (guest_profile_id) REFERENCES guest_profiles (id),
    CONSTRAINT fk_my_plans_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uk_my_plans_guest_trip_request UNIQUE (guest_profile_id, trip_request_id)
);

CREATE TABLE my_plan_items
(
    my_plan_id       BIGINT NOT NULL,
    day_no           INT    NOT NULL,
    sort_order       INT    NOT NULL,
    proposal_slot_id BIGINT NOT NULL,
    CONSTRAINT pk_my_plan_items PRIMARY KEY (my_plan_id, day_no, sort_order),
    CONSTRAINT fk_my_plan_items_my_plan FOREIGN KEY (my_plan_id) REFERENCES my_plans (id),
    CONSTRAINT fk_my_plan_items_proposal_slot FOREIGN KEY (proposal_slot_id) REFERENCES proposal_slots (id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT uk_my_plan_items_slot UNIQUE (my_plan_id, proposal_slot_id),
    CONSTRAINT chk_my_plan_items_day_no CHECK (day_no >= 1),
    CONSTRAINT chk_my_plan_items_sort_order CHECK (sort_order >= 1)
);
