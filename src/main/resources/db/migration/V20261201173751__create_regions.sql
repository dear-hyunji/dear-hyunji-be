CREATE TABLE regions
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    code          VARCHAR(50)  NOT NULL,
    type          VARCHAR(20)  NOT NULL,
    name          VARCHAR(100) NOT NULL,
    parent_id     BIGINT       NULL,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    display_order INT          NOT NULL DEFAULT 0,
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_regions PRIMARY KEY (id),
    CONSTRAINT uk_regions_code UNIQUE (code),
    CONSTRAINT uk_regions_parent_name UNIQUE (parent_id, name),
    CONSTRAINT fk_regions_parent FOREIGN KEY (parent_id) REFERENCES regions (id),
    CONSTRAINT chk_regions_type CHECK (type IN ('REGION_GROUP', 'TRAVEL_ZONE')),
    CONSTRAINT chk_regions_parent_by_type CHECK (
        (type = 'REGION_GROUP' AND parent_id IS NULL)
        OR (type = 'TRAVEL_ZONE' AND parent_id IS NOT NULL)
    )
);

CREATE INDEX idx_regions_type_active_order
    ON regions (type, active, display_order, code);

CREATE INDEX idx_regions_parent_active_order
    ON regions (parent_id, active, display_order, code);
