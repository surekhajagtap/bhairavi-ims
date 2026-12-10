-- =============================================================================================
-- V006: employee profile (EMP-01..03, TRD section 4). One profile per login (app_user); salary is one monthly
-- amount in paise (owner, 9 Dec 2026: no history or payslips). Documents live in stored_file (entity EMPLOYEE).
-- =============================================================================================
CREATE TABLE employee_profile (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES app_user (id),
    photo_file_id   uuid REFERENCES stored_file (id),
    joining_date    date,
    salary          bigint,                  -- monthly, paise
    address         text,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    deleted_at      timestamptz,
    CONSTRAINT employee_profile_user_uq UNIQUE (user_id),
    CONSTRAINT employee_profile_salary_chk CHECK (salary IS NULL OR salary >= 0)
);
