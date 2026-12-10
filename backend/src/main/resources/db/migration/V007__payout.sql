-- =============================================================================================
-- V007: payouts (PAY-01..03, TRD section 4 and 6.1).
-- Rows are created when an investment is activated (same transaction) from the stored terms; open tenures keep
-- the next 12 months of rows (nightly job). Investor, owner (investment creator, for OWN/TEAM scope) and Ref. No.
-- are copied so the payout module does not read the investment table. Payouts are money records: never deleted.
-- Owner decisions (9 Dec 2026): mark paid = full scheduled amount, no TDS in R1, PhonePe is a payment mode.
-- =============================================================================================
CREATE TABLE payout (
    id              uuid PRIMARY KEY,
    investment_id   uuid         NOT NULL REFERENCES investment (id),
    investor_id     uuid         NOT NULL REFERENCES investor (id),
    owner_id        uuid,                    -- creator of the investment (data scope)
    ref_no          varchar(20)  NOT NULL,
    seq_no          integer      NOT NULL,
    due_date        date         NOT NULL,
    amount          bigint       NOT NULL,   -- paise
    kind            varchar(10)  NOT NULL,
    status          varchar(10)  NOT NULL DEFAULT 'DUE',
    paid_on         date,
    paid_mode       varchar(10),
    paid_ref        varchar(60),
    paid_by         uuid,
    remark          text,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT payout_row_uq UNIQUE (investment_id, seq_no, kind),
    CONSTRAINT payout_amount_chk CHECK (amount > 0),
    CONSTRAINT payout_kind_chk CHECK (kind IN ('RETURN', 'MATURITY')),
    CONSTRAINT payout_status_chk CHECK (status IN ('DUE', 'PAID', 'OVERDUE', 'SKIPPED')),
    CONSTRAINT payout_mode_chk CHECK (paid_mode IS NULL OR paid_mode IN ('CASH', 'CHEQUE', 'UPI', 'NEFT', 'PHONEPE')),
    CONSTRAINT payout_paid_chk CHECK (status <> 'PAID' OR (paid_on IS NOT NULL AND paid_mode IS NOT NULL))
);
CREATE INDEX payout_due_idx ON payout (status, due_date);
CREATE INDEX payout_investor_idx ON payout (investor_id);
CREATE INDEX payout_owner_idx ON payout (owner_id);

-- PhonePe as a payment mode (owner decision E, 9 Dec 2026).
ALTER TABLE investment DROP CONSTRAINT investment_mode_chk;
ALTER TABLE investment ADD CONSTRAINT investment_mode_chk CHECK (mode IN ('CASH', 'CHEQUE', 'UPI', 'NEFT', 'PHONEPE'));
