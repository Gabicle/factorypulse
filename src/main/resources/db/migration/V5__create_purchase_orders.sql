CREATE TABLE purchase_orders
(
    id                     TEXT PRIMARY KEY,
    supplier_id            TEXT        NOT NULL,
    component_id           TEXT        NOT NULL,

    ordered_quantity       BIGINT      NOT NULL
        CHECK (ordered_quantity > 0),

    received_quantity      BIGINT      NOT NULL
        CHECK (
            received_quantity >= 0
                AND received_quantity <= ordered_quantity
            ),

    expected_delivery_date DATE        NOT NULL,

    status                 TEXT        NOT NULL
        CHECK (status IN (
                          'OPEN',
                          'PARTIALLY_RECEIVED',
                          'RECEIVED',
                          'CANCELLED'
            )),

    source_version         BIGINT      NOT NULL
        CHECK (source_version > 0),

    source_updated_at      TIMESTAMPTZ NOT NULL,

    CHECK (length(btrim(id)) > 0),
    CHECK (length(btrim(supplier_id)) > 0),
    CHECK (length(btrim(component_id)) > 0),

    CHECK (
        (status = 'OPEN' AND received_quantity = 0)
            OR
        (status = 'PARTIALLY_RECEIVED'
            AND received_quantity > 0
            AND received_quantity < ordered_quantity)
            OR
        (status = 'RECEIVED'
            AND received_quantity = ordered_quantity)
            OR
        (status = 'CANCELLED'
            AND received_quantity < ordered_quantity)
        )
);

CREATE INDEX idx_purchase_orders_component_id
    ON purchase_orders (component_id);