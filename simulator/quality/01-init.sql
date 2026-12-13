CREATE TABLE inspection_results
(
    inspection_ref  TEXT PRIMARY KEY,
    material_code   TEXT        NOT NULL,
    inspected_units BIGINT      NOT NULL,
    failed_units    BIGINT      NOT NULL,
    inspected_at    TIMESTAMPTZ NOT NULL,
    revision        BIGINT      NOT NULL,
    last_modified   TIMESTAMPTZ NOT NULL
);

INSERT INTO inspection_results
VALUES
    (
        'QI-1001',
        'BR-208',
        1000,
        50,
        '2026-12-10T09:00:00Z',
        1,
        '2026-12-10T10:00:00Z'
    ),
    (
        'QI-1002',
        'BL-100',
        500,
        20,
        '2026-12-10T09:00:00Z',
        1,
        '2026-12-10T10:00:00Z'
    ),
    (
        'QI-1003',
        'SH-300',
        200,
        10,
        '2026-12-10T09:00:00Z',
        1,
        '2026-12-10T10:00:00Z'
    );

\getenv reader_password QUALITY_READER_PASSWORD

CREATE ROLE quality_reader
    LOGIN PASSWORD :'reader_password';

GRANT CONNECT ON DATABASE quality_source
    TO quality_reader;

GRANT USAGE ON SCHEMA public
    TO quality_reader;

GRANT SELECT ON TABLE inspection_results
    TO quality_reader;