-- =============================================================================================
-- V014: attendance (ATT-01..05, 07; TRD 4 and 6.4). One row per person per working date (IST). Times are the
-- server's clock. Locations are kept for the record; the activity log stores distance and status, not coordinates.
-- =============================================================================================
CREATE TABLE attendance (
    id              uuid PRIMARY KEY,
    user_id         uuid          NOT NULL REFERENCES app_user (id),
    work_date       date          NOT NULL,
    status          varchar(12)   NOT NULL,
    in_at           timestamptz,
    in_lat          numeric(9, 6),
    in_lng          numeric(9, 6),
    in_accuracy     numeric(7, 1),
    in_mocked       boolean       NOT NULL DEFAULT false,
    in_distance_m   integer,
    minutes_late    integer       NOT NULL DEFAULT 0,
    late_reason     text,
    task_id         uuid,                         -- outside-office to-do that allowed the check-in (ATT-04)
    out_at          timestamptz,
    out_lat         numeric(9, 6),
    out_lng         numeric(9, 6),
    out_accuracy    numeric(7, 1),
    out_mocked      boolean       NOT NULL DEFAULT false,
    out_distance_m  integer,
    worked_min      integer,
    flagged         boolean       NOT NULL DEFAULT false,
    flag_reason     varchar(200),
    created_at      timestamptz   NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz   NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT attendance_day_uq UNIQUE (user_id, work_date),
    CONSTRAINT attendance_status_chk CHECK (status IN ('PRESENT', 'LATE', 'OUT_ON_DUTY', 'ABSENT')),
    CONSTRAINT attendance_late_chk CHECK (status <> 'LATE' OR late_reason IS NOT NULL)
);
CREATE INDEX attendance_date_idx ON attendance (work_date);

-- Working defaults until the owner answers (Phase 4 plan, 15 Dec 2026): office 8:00–19:00, 10 minutes grace,
-- 100 m radius, Sunday off. Only when office hours were never saved. The office GPS position stays empty: check-in
-- is refused (OFFICE_NOT_SET) until the Super Admin sets it in Settings → Office.
UPDATE firm_settings SET office_start = '08:00', office_end = '19:00', grace_min = 10, radius_m = 100,
                         weekly_off = '{7}'
 WHERE office_start IS NULL AND office_end IS NULL;

-- 2027 holidays with fixed dates (Maharashtra); festival holidays (Holi, Gudi Padwa, Ganesh Chaturthi, Diwali …)
-- change every year and are added by the Super Admin in Settings → Holidays.
INSERT INTO holiday (id, holiday_date, name)
SELECT gen_random_uuid(), d, n FROM (VALUES
    (DATE '2027-01-26', 'Republic Day'),
    (DATE '2027-02-19', 'Chhatrapati Shivaji Maharaj Jayanti'),
    (DATE '2027-04-14', 'Dr. Babasaheb Ambedkar Jayanti'),
    (DATE '2027-05-01', 'Maharashtra Day'),
    (DATE '2027-08-15', 'Independence Day'),
    (DATE '2027-10-02', 'Mahatma Gandhi Jayanti'),
    (DATE '2027-12-25', 'Christmas')
) AS h(d, n)
WHERE NOT EXISTS (SELECT 1 FROM holiday x WHERE x.holiday_date = h.d AND x.deleted_at IS NULL);
