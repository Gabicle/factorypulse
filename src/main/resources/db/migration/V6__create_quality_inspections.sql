CREATE TABLE quality_inspections
(
    id                TEXT PRIMARY KEY,
    component_id      TEXT        NOT NULL,

    inspected_quantity BIGINT     NOT NULL
        CHECK (inspected_quantity > 0),

    rejected_quantity BIGINT      NOT NULL
        CHECK (
            rejected_quantity >= 0
                AND rejected_quantity <= inspected_quantity
            ),

    inspected_at      TIMESTAMPTZ NOT NULL,

    source_version    BIGINT      NOT NULL
        CHECK (source_version > 0),

    source_updated_at TIMESTAMPTZ NOT NULL,

    CHECK (length(btrim(id)) > 0),
    CHECK (length(btrim(component_id)) > 0),
    CHECK (source_updated_at >= inspected_at)
);

CREATE INDEX idx_quality_inspections_component_time
    ON quality_inspections (component_id, inspected_at DESC, id);