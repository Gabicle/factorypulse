CREATE TABLE ingestion_checkpoints
(
    source_key              TEXT PRIMARY KEY
        CHECK (length(btrim(source_key)) > 0),

    last_processed_sequence BIGINT      NOT NULL DEFAULT 0
        CHECK (last_processed_sequence >= 0),

    updated_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);