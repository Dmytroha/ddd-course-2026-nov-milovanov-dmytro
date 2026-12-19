-- Read model of the accounts context (CQRS query side). Idempotent: runs at every startup.
-- Filled only by AccountsProjectionHandler (through the AccountProjectionStore port).
CREATE TABLE IF NOT EXISTS accounts_projection (
    account_id           UUID PRIMARY KEY,
    owner                TEXT        NOT NULL,
    balance              NUMERIC     NOT NULL,
    created_date         TIMESTAMPTZ NOT NULL,
    last_sequence_number BIGINT      NOT NULL
);
