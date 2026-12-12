CREATE TABLE inventory_snapshots
(
    component_id      TEXT PRIMARY KEY,

    on_hand_quantity  BIGINT      NOT NULL
        CHECK (on_hand_quantity >= 0),

    reserved_quantity BIGINT      NOT NULL
        CHECK (reserved_quantity >= 0),

    rejected_quantity BIGINT      NOT NULL
        CHECK (rejected_quantity >= 0),

    source_version    BIGINT      NOT NULL
        CHECK (source_version > 0),

    source_updated_at TIMESTAMPTZ NOT NULL,

    CHECK (length(btrim(component_id)) > 0),

    CHECK (
        reserved_quantity <= on_hand_quantity - rejected_quantity
        )
);