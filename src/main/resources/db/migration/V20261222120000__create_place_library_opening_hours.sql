-- 장소함 장소의 요일별 영업 시간. 행이 없는 요일은 '모름'이다. 마감이 오픈보다 이르면 자정을 넘겨 닫는다.
CREATE TABLE place_library_opening_hours
(
    place_library_item_id BIGINT      NOT NULL,
    day_of_week           VARCHAR(10) NOT NULL,
    open_time             TIME        NOT NULL,
    close_time            TIME        NOT NULL,
    CONSTRAINT pk_place_library_opening_hours PRIMARY KEY (place_library_item_id, day_of_week),
    CONSTRAINT fk_place_library_opening_hours_item
        FOREIGN KEY (place_library_item_id) REFERENCES place_library_items (id)
            ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_place_library_opening_hours_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')
    ),
    CONSTRAINT chk_place_library_opening_hours_range CHECK (open_time <> close_time)
);
