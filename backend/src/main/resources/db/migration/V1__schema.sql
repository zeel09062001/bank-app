-- NovaBank schema. Money is stored as whole paise (1 INR = 100 paise).

CREATE SEQUENCE IF NOT EXISTS account_number_seq START 100000001;

CREATE TABLE accounts (
    id             SERIAL PRIMARY KEY,
    account_number VARCHAR(20)  NOT NULL UNIQUE DEFAULT ('NB' || nextval('account_number_seq')),
    holder_name    VARCHAR(100) NOT NULL,
    account_type   VARCHAR(10)  NOT NULL CHECK (account_type IN ('savings', 'current')),
    balance_paise  BIGINT       NOT NULL DEFAULT 0 CHECK (balance_paise >= 0),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE TABLE transactions (
    id                   BIGSERIAL PRIMARY KEY,
    account_id           INT          NOT NULL REFERENCES accounts(id),
    type                 VARCHAR(20)  NOT NULL CHECK (type IN ('deposit', 'withdrawal', 'transfer_in', 'transfer_out')),
    amount_paise         BIGINT       NOT NULL CHECK (amount_paise > 0),
    balance_after_paise  BIGINT       NOT NULL,
    counterparty_account VARCHAR(20),
    description          VARCHAR(140),
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_txn_account ON transactions (account_id, created_at DESC);
