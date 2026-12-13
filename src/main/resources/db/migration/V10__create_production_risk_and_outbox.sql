CREATE TABLE production_risk_assessments (
    order_id TEXT PRIMARY KEY REFERENCES production_orders (id),
    assessment JSONB NOT NULL,
    assessed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE production_risk_outbox (
    sequence BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id UUID NOT NULL UNIQUE,
    order_id TEXT NOT NULL REFERENCES production_orders (id),
    payload JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ
);

CREATE TABLE production_risk_refresh_lock (
    id BOOLEAN PRIMARY KEY CHECK (id)
);
INSERT INTO production_risk_refresh_lock VALUES (TRUE);
