-- =============================================================================================
-- V004: investments (INVT-01..05, 08). TRD section 4 plus the owner's rules of 6–7 Dec 2026:
--  * first_payout_date / payout_day are stored (defaults computed in the app, editable by staff);
--  * staff investments go DRAFT -> PENDING_APPROVAL -> ACTIVE, Admin / Super Admin approve or reject;
--  * ref_no (MOINnnn/yyyy, FTINnnn/yyyy) is taken only on activation, so drafts have none.
-- Money is paise (bigint), rates are basis points. Investments are money records: never deleted.
-- security_cheque_id gets its foreign key with the cheque register (V005).
-- =============================================================================================
CREATE TABLE investment (
    id                          uuid PRIMARY KEY,
    ref_no                      varchar(20),
    investor_id                 uuid         NOT NULL REFERENCES investor (id),
    invest_date                 date         NOT NULL,
    amount                      bigint       NOT NULL,
    mode                        varchar(10)  NOT NULL,
    type                        varchar(10)  NOT NULL,
    rate_bp                     integer,
    rate_basis                  varchar(10),
    frequency                   varchar(12),
    custom_every                integer,
    custom_unit                 varchar(6),
    payout_day                  integer,
    first_payout_date           date,
    payout_mode                 varchar(10),
    payout_amount               bigint,       -- what is paid per period (calculated, or the Admin override)
    payout_amount_calculated    bigint,       -- what the formula gives; differs from payout_amount after an override
    override_reason             text,
    tenure_type                 varchar(12)  NOT NULL,
    notice_days                 integer,
    tenure_months               integer,
    maturity_date               date,
    maturity_amount             bigint,
    status                      varchar(20)  NOT NULL,
    security_cheque_id          uuid,
    remarks                     text,
    submitted_at                timestamptz,
    decided_by                  uuid,
    decided_at                  timestamptz,
    rejection_reason            text,
    activated_at                timestamptz,
    created_at                  timestamptz  NOT NULL DEFAULT now(),
    created_by                  uuid,
    updated_at                  timestamptz  NOT NULL DEFAULT now(),
    updated_by                  uuid,
    version                     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT investment_ref_no_uq UNIQUE (ref_no),
    CONSTRAINT investment_amount_chk CHECK (amount > 0),
    CONSTRAINT investment_type_chk CHECK (type IN ('MONTHLY', 'FIXED')),
    CONSTRAINT investment_mode_chk CHECK (mode IN ('CASH', 'CHEQUE', 'UPI', 'NEFT')),
    CONSTRAINT investment_status_chk CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'ACTIVE', 'NOTICE_GIVEN',
                                                       'MATURED', 'CANCELLED')),
    CONSTRAINT investment_tenure_chk CHECK (tenure_type IN ('OPEN', 'FIXED_MONTHS')),
    CONSTRAINT investment_payout_day_chk CHECK (payout_day IS NULL OR payout_day BETWEEN 1 AND 31),
    CONSTRAINT investment_rate_chk CHECK (rate_bp IS NULL OR rate_bp > 0),
    -- An active (or later) investment always has its Ref. No.
    CONSTRAINT investment_ref_when_active_chk CHECK (status IN ('DRAFT', 'PENDING_APPROVAL') OR ref_no IS NOT NULL)
);

CREATE INDEX investment_investor_idx ON investment (investor_id);
CREATE INDEX investment_status_idx ON investment (status);
CREATE INDEX investment_created_by_idx ON investment (created_by);

-- New right INVESTMENT:ACTIVATE (owner, 7 Dec 2026): ticked by default for the Admin role, so existing active Admins
-- get it too. Super Admin holds every right without rows.
INSERT INTO user_permission (id, user_id, permission_code, scope)
SELECT gen_random_uuid(), u.id, 'INVESTMENT:ACTIVATE', 'ALL'
FROM app_user u
WHERE u.role = 'ADMIN' AND u.deleted_at IS NULL
ON CONFLICT (user_id, permission_code) DO NOTHING;
