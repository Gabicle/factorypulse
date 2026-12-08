CREATE TABLE production_orders (
                                   id TEXT PRIMARY KEY,
                                   product_id TEXT NOT NULL,

                                   quantity INTEGER NOT NULL
                                       CHECK (quantity > 0),

                                   planned_start_date DATE NOT NULL,

                                   priority TEXT NOT NULL
                                       CHECK (priority IN ('LOW', 'NORMAL', 'HIGH')),

                                   status TEXT NOT NULL
                                       CHECK (status IN (
                                                         'PLANNED',
                                                         'IN_PROGRESS',
                                                         'COMPLETED',
                                                         'CANCELLED'
                                           )),

                                   source_version BIGINT NOT NULL
                                       CHECK (source_version > 0),

                                   source_updated_at TIMESTAMPTZ NOT NULL,

                                   CHECK (length(btrim(id)) > 0),
                                   CHECK (length(btrim(product_id)) > 0)
);