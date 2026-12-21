-- 행정안전부 인허가데이터를 로컬에 적재해 카카오 장소의 영업 상태를 확인한다 (ADR-0006).
CREATE TABLE public_business_licenses
(
    id                      BIGINT         NOT NULL AUTO_INCREMENT,
    source                  VARCHAR(50)    NOT NULL,
    management_no           VARCHAR(100)   NOT NULL,
    local_government_code   VARCHAR(10)    NOT NULL,
    business_name           VARCHAR(200)   NOT NULL,
    normalized_name         VARCHAR(200)   NOT NULL,
    road_address            VARCHAR(300)   NULL,
    normalized_road_address VARCHAR(200)   NULL,
    jibun_address           VARCHAR(300)   NULL,
    status                  VARCHAR(20)    NOT NULL,
    status_code             VARCHAR(10)    NOT NULL,
    closed_date             DATE           NULL,
    latitude                DECIMAL(10, 8) NULL,
    longitude               DECIMAL(11, 8) NULL,
    source_updated_at       DATETIME(6)    NOT NULL,
    synced_at               DATETIME(6)    NOT NULL,
    CONSTRAINT pk_public_business_licenses PRIMARY KEY (id),
    CONSTRAINT uk_public_business_licenses_source_no UNIQUE (source, management_no),
    CONSTRAINT chk_public_business_licenses_status CHECK (
        status IN ('OPEN', 'SUSPENDED', 'CLOSED', 'OTHER')
    )
);

CREATE INDEX idx_public_business_licenses_road
    ON public_business_licenses (normalized_road_address);

CREATE INDEX idx_public_business_licenses_coordinates
    ON public_business_licenses (latitude, longitude);

CREATE INDEX idx_public_business_licenses_name
    ON public_business_licenses (normalized_name);

CREATE TABLE public_business_sync_states
(
    source             VARCHAR(50)  NOT NULL,
    last_success_point DATETIME(6)  NULL,
    last_run_at        DATETIME(6)  NULL,
    last_error         VARCHAR(500) NULL,
    CONSTRAINT pk_public_business_sync_states PRIMARY KEY (source)
);
