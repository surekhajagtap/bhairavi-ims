-- Phase 3 step 4: daily jobs that run once a day at a time set in Settings (morning reminders, end-of-day overdue
-- escalation). A row means "this job finished for this business date (IST)"; the job checks it every minute.
-- Alerts themselves are also de-duplicated per user (notification.dedupe_key), so a re-run never sends twice.
CREATE TABLE daily_job_run (
    job_name  varchar(64) NOT NULL,
    run_date  date        NOT NULL,
    done_at   timestamptz NOT NULL,
    PRIMARY KEY (job_name, run_date)
);

-- Alerts list one item per line (owner, 11 Dec 2026): the structured content (message, lines, total) used by the bell
-- and the email. body keeps the same text as plain lines for phone pop-ups.
ALTER TABLE notification ADD COLUMN content jsonb;
