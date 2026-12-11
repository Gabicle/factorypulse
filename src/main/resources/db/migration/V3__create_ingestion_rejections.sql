CREATE TABLE ingestion_rejections
(
    source_key      TEXT        NOT NULL,
    sequence        BIGINT      NOT NULL,
    source_order_id TEXT,
    category        TEXT        NOT NULL,
    reason          TEXT        NOT NULL,
    status          TEXT        NOT NULL DEFAULT 'OPEN',
    rejected_at     TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at     TIMESTAMPTZ,
    resolution_note TEXT,

    PRIMARY KEY (source_key, sequence),

    CHECK (length(btrim(source_key)) > 0),
    CHECK (sequence > 0),
    CHECK (category IN ('INVALID', 'CONFLICT')),
    CHECK (length(btrim(reason)) > 0),
    CHECK (status IN ('OPEN', 'RESOLVED', 'IGNORED')),

    CHECK (
        (
            status = 'OPEN'
                AND resolved_at IS NULL
                AND resolution_note IS NULL
            )
            OR
        (
            status IN ('RESOLVED', 'IGNORED')
                AND resolved_at IS NOT NULL
                AND resolved_at >= rejected_at
                AND resolution_note IS NOT NULL
                AND length(btrim(resolution_note)) > 0
            )
        )
);

CREATE INDEX idx_ingestion_rejections_open
    ON ingestion_rejections (rejected_at) WHERE status = 'OPEN';