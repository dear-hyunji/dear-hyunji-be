ALTER TABLE trip_requests
    ADD COLUMN view_count BIGINT NOT NULL DEFAULT 0;

ALTER TABLE trip_requests
    ADD CONSTRAINT chk_trip_requests_view_count CHECK (view_count >= 0);

CREATE INDEX idx_trip_requests_status_views
    ON trip_requests (status, view_count, id);

CREATE INDEX idx_trip_requests_status_id
    ON trip_requests (status, id);
