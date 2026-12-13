CREATE TABLE supplier_delivery_estimates
(
    purchase_order_id      TEXT        NOT NULL,
    supplier_id            TEXT        NOT NULL,
    expected_delivery_date DATE        NOT NULL,

    supplier_revision      BIGINT      NOT NULL
        CHECK (supplier_revision > 0),

    occurred_at            TIMESTAMPTZ NOT NULL,

    PRIMARY KEY (purchase_order_id, supplier_id),

    CHECK (length(btrim(purchase_order_id)) > 0),
    CHECK (length(btrim(supplier_id)) > 0)
);