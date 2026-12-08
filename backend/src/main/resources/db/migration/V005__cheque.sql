-- =============================================================================================
-- V005: cheque register (CHQ-01..05, 07, 08; TRD section 4 and 6.3).
-- A leaf is issued only once: issue = UPDATE ... WHERE status = 'AVAILABLE' AND version = ?, plus the unique
-- (book_id, cheque_no) key. Every change writes a cheque_event row. Bank account numbers are AES-GCM ciphertext.
-- =============================================================================================
CREATE TABLE bank_account (
    id              uuid PRIMARY KEY,
    bank            varchar(120) NOT NULL,
    branch          varchar(120),
    account_no_enc  text         NOT NULL,
    ifsc            varchar(11)  NOT NULL,
    active          boolean      NOT NULL DEFAULT true,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    deleted_at      timestamptz,
    CONSTRAINT bank_account_ifsc_chk CHECK (ifsc ~ '^[A-Z]{4}0[A-Z0-9]{6}$')
);

CREATE TABLE cheque_book (
    id              uuid PRIMARY KEY,
    bank_account_id uuid         NOT NULL REFERENCES bank_account (id),
    first_no        varchar(10)  NOT NULL,   -- kept as text: cheque numbers keep their leading zeros
    last_no         varchar(10)  NOT NULL,
    leaf_count      integer      NOT NULL,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT cheque_book_count_chk CHECK (leaf_count BETWEEN 1 AND 500)
);
CREATE INDEX cheque_book_account_idx ON cheque_book (bank_account_id);

CREATE TABLE cheque_leaf (
    id              uuid PRIMARY KEY,
    book_id         uuid         NOT NULL REFERENCES cheque_book (id),
    cheque_no       varchar(10)  NOT NULL,
    status          varchar(16)  NOT NULL DEFAULT 'AVAILABLE',
    purpose         varchar(24),
    issued_to       varchar(200),
    amount          bigint,                  -- paise
    cheque_date     date,                    -- null = BLANK
    maturity_date   date,                    -- null = BLANK
    investment_id   uuid,
    remark          text,
    colour          varchar(8),              -- GREEN / RED / null, chosen by staff (CHQ-05)
    issued_at       timestamptz,
    issued_by       uuid,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT cheque_leaf_book_no_uq UNIQUE (book_id, cheque_no),
    CONSTRAINT cheque_leaf_status_chk CHECK (status IN ('AVAILABLE', 'ISSUED', 'STOP_REQUIRED', 'STOPPED',
                                                       'NOT_PRESENT', 'RETURNED', 'CANCELLED')),
    CONSTRAINT cheque_leaf_purpose_chk CHECK (purpose IS NULL OR purpose IN ('INVESTMENT_SECURITY', 'LOAN_PDC',
                                                                            'LOAN_CLOSURE', 'OTHER')),
    CONSTRAINT cheque_leaf_colour_chk CHECK (colour IS NULL OR colour IN ('GREEN', 'RED')),
    CONSTRAINT cheque_leaf_amount_chk CHECK (amount IS NULL OR amount > 0),
    -- An issued leaf always says to whom and why.
    CONSTRAINT cheque_leaf_issued_chk CHECK (status IN ('AVAILABLE', 'NOT_PRESENT', 'CANCELLED')
                                             OR (purpose IS NOT NULL AND issued_to IS NOT NULL))
);
CREATE INDEX cheque_leaf_status_idx ON cheque_leaf (book_id, status);
-- One security cheque per investment.
CREATE UNIQUE INDEX cheque_leaf_investment_uq ON cheque_leaf (investment_id) WHERE investment_id IS NOT NULL;

CREATE TABLE cheque_event (
    id              uuid PRIMARY KEY,
    leaf_id         uuid         NOT NULL REFERENCES cheque_leaf (id),
    event           varchar(16)  NOT NULL,   -- ISSUED, STATUS, COLOUR
    from_status     varchar(16),
    to_status       varchar(16),
    remark          text,
    at              timestamptz  NOT NULL,
    actor_id        uuid
);
CREATE INDEX cheque_event_leaf_idx ON cheque_event (leaf_id, at);

ALTER TABLE investment
    ADD CONSTRAINT investment_security_cheque_fk FOREIGN KEY (security_cheque_id) REFERENCES cheque_leaf (id);
