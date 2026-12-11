CREATE TABLE trip_request_clarifications
(
    trip_request_id BIGINT       NOT NULL,
    sort_order      INT          NOT NULL,
    quote           VARCHAR(100) NOT NULL,
    question        VARCHAR(100) NOT NULL,
    answer          VARCHAR(30)  NOT NULL,
    CONSTRAINT pk_trip_request_clarifications PRIMARY KEY (trip_request_id, sort_order),
    CONSTRAINT fk_trip_request_clarifications_trip_request FOREIGN KEY (trip_request_id) REFERENCES trip_requests (id),
    CONSTRAINT chk_trip_request_clarifications_sort_order CHECK (sort_order BETWEEN 1 AND 3)
);
