CREATE TABLE supplier_delivery_inbox
(
    event_id               UUID PRIMARY KEY,

    purchase_order_id      TEXT        NOT NULL,
    supplier_id            TEXT        NOT NULL,
    expected_delivery_date DATE        NOT NULL,

    supplier_revision      BIGINT      NOT NULL
        CHECK (supplier_revision > 0),

    occurred_at            TIMESTAMPTZ NOT NULL,

    outcome                TEXT        NOT NULL DEFAULT 'PENDING'
        CHECK (outcome IN (
                           'PENDING',
                           'APPLIED',
                           'STALE',
                           'DUPLICATE',
                           'CONFLICT'
            )),

    recorded_at            TIMESTAMPTZ NOT NULL
                                                DEFAULT CURRENT_TIMESTAMP,

    CHECK (length(btrim(purchase_order_id)) > 0),
    CHECK (length(btrim(supplier_id)) > 0)
);