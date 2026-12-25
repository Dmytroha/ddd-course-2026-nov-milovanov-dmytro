-- Read model of the accounts context (CQRS query side). Idempotent: runs at every startup.
-- Filled only by AccountsProjectionHandler (through the AccountProjectionStore port).
CREATE TABLE IF NOT EXISTS accounts_projection (
    account_id           UUID PRIMARY KEY,
    owner                TEXT        NOT NULL,
    balance              NUMERIC     NOT NULL,
    created_date         TIMESTAMPTZ NOT NULL,
    last_sequence_number BIGINT      NOT NULL
);

-- Read model of the budgets context. Keyed by the period (domain meaning), not by a surrogate id.
-- Filled only by BudgetsProjectionHandler (through the BudgetProjectionStore port).
CREATE TABLE IF NOT EXISTS budgets_projection (
    period               TEXT PRIMARY KEY,
    budget_id            UUID    NOT NULL,
    limit_amount         NUMERIC NOT NULL,
    spent_amount         NUMERIC NOT NULL DEFAULT 0,
    is_exceeded          BOOLEAN NOT NULL DEFAULT false,
    last_sequence_number BIGINT  NOT NULL
);
