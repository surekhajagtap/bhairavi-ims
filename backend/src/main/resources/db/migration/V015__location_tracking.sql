-- =============================================================================================
-- V015: location tracking of staff phones (owner / client, 16 Dec 2026; ADR-005). Not in the PRD R1 list – added
-- on request. Points are sent by the phone while tracking is on (see tracking_mode); the server refuses points
-- outside the allowed window, so nothing is kept from outside working time in WORK_HOURS mode.
-- Location points are not money records: they are deleted after tracking_retention_days (purge job).
-- =============================================================================================
ALTER TABLE firm_settings ADD COLUMN tracking_enabled boolean NOT NULL DEFAULT true;
-- WORK_HOURS: office hours on working days, plus while an outside-office to-do is open. ALWAYS: while logged in.
ALTER TABLE firm_settings ADD COLUMN tracking_mode varchar(12) NOT NULL DEFAULT 'WORK_HOURS'
    CONSTRAINT firm_tracking_mode_chk CHECK (tracking_mode IN ('WORK_HOURS', 'ALWAYS'));
ALTER TABLE firm_settings ADD COLUMN tracking_interval_min integer NOT NULL DEFAULT 15
    CONSTRAINT firm_tracking_interval_chk CHECK (tracking_interval_min BETWEEN 5 AND 120);
ALTER TABLE firm_settings ADD COLUMN tracking_retention_days integer NOT NULL DEFAULT 180
    CONSTRAINT firm_tracking_retention_chk CHECK (tracking_retention_days BETWEEN 7 AND 400);

CREATE TABLE location_point (
    id           uuid PRIMARY KEY,
    user_id      uuid          NOT NULL REFERENCES app_user (id),
    recorded_at  timestamptz   NOT NULL,      -- phone time of the GPS fix (checked against the server time)
    received_at  timestamptz   NOT NULL DEFAULT now(),
    lat          numeric(9, 6) NOT NULL,
    lng          numeric(9, 6) NOT NULL,
    accuracy_m   numeric(7, 1),
    mocked       boolean       NOT NULL DEFAULT false,
    source       varchar(12)   NOT NULL,      -- BACKGROUND, TASK_START, TASK_DONE, TASK_REACHED
    task_id      uuid,
    CONSTRAINT location_point_source_chk CHECK (source IN ('BACKGROUND', 'TASK_START', 'TASK_DONE', 'TASK_REACHED'))
);
CREATE INDEX location_point_user_time_idx ON location_point (user_id, recorded_at);
CREATE INDEX location_point_task_idx ON location_point (task_id) WHERE task_id IS NOT NULL;
-- The phone may send the same queued point twice after a network error.
CREATE UNIQUE INDEX location_point_dedupe_uq ON location_point (user_id, recorded_at, source);

-- DPDP Act 2023: each person agrees once, in the app, before tracking starts.
CREATE TABLE tracking_consent (
    user_id      uuid PRIMARY KEY REFERENCES app_user (id),
    agreed_at    timestamptz  NOT NULL,
    text_version varchar(20)  NOT NULL,
    withdrawn_at timestamptz
);

-- Outside-office to-dos: where the work is, so the app can show how far the person was from it.
ALTER TABLE task ADD COLUMN place_text varchar(200);
ALTER TABLE task ADD COLUMN place_lat numeric(9, 6);
ALTER TABLE task ADD COLUMN place_lng numeric(9, 6);
