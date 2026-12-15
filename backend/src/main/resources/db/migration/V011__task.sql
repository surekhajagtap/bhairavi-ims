-- =============================================================================================
-- V011: to-dos with TAT (PRD 4.2: TASK-01..03, 05, 06, 08, 09; TRD section 4 and 6.5).
-- One row per person: a to-do given to several people is several rows with the same group_id, so each person has
-- their own status and colour. Times are UTC; TAT is counted in office working minutes (WorkCalendar).
-- amber_at / due_at / escalate_at are worked out when the to-do is given (or reopened), so the colour job only
-- compares times. Automatic to-dos carry auto_key (unique) so a reminder that runs again does not make a second one.
-- =============================================================================================
CREATE TABLE task_type (
    id              uuid PRIMARY KEY,
    name            varchar(60)  NOT NULL,
    default_tat_min integer      NOT NULL,
    auto_source     varchar(30),             -- PAYOUT, OCCASION: used by automatic to-dos
    active          boolean      NOT NULL DEFAULT true,
    sort_order      integer      NOT NULL DEFAULT 0,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT task_type_name_uq UNIQUE (name),
    CONSTRAINT task_type_tat_chk CHECK (default_tat_min > 0)
);

-- Owner decision 6 (9 Dec 2026): Payout 4 h, KYC follow-up 8 h, Visit 8 h, Bank work 4 h, Other 8 h.
INSERT INTO task_type (id, name, default_tat_min, auto_source, sort_order) VALUES
    ('01930000-0000-7000-8000-000000000001', 'Payout', 240, 'PAYOUT', 1),
    ('01930000-0000-7000-8000-000000000002', 'KYC follow-up', 480, NULL, 2),
    ('01930000-0000-7000-8000-000000000003', 'Visit', 480, NULL, 3),
    ('01930000-0000-7000-8000-000000000004', 'Bank work', 240, NULL, 4),
    ('01930000-0000-7000-8000-000000000005', 'Other', 480, 'OCCASION', 5);

CREATE TABLE task (
    id              uuid PRIMARY KEY,
    group_id        uuid         NOT NULL,   -- same for all copies of a to-do given to several people
    title           varchar(200) NOT NULL,
    details         text,
    type_id         uuid         REFERENCES task_type (id),
    assignee_id     uuid         NOT NULL REFERENCES app_user (id),
    assigner_id     uuid         REFERENCES app_user (id), -- NULL = made by the app (automatic to-do)
    priority        varchar(10)  NOT NULL DEFAULT 'NORMAL',
    outside_office  boolean      NOT NULL DEFAULT false,
    entity_type     varchar(40),
    entity_id       uuid,
    auto_key        varchar(120),
    started_at      timestamptz  NOT NULL,   -- TAT counts from here (given or reopened)
    tat_min         integer      NOT NULL,
    amber_at        timestamptz  NOT NULL,
    due_at          timestamptz  NOT NULL,
    escalate_at     timestamptz  NOT NULL,
    status          varchar(12)  NOT NULL DEFAULT 'TODO',
    sla_state       varchar(6)   NOT NULL DEFAULT 'GREEN',
    escalated       boolean      NOT NULL DEFAULT false,
    paused_min      integer      NOT NULL DEFAULT 0,       -- TASK-04 on hold (R2)
    recurrence_rule varchar(60),                           -- TASK-07 (R2)
    parent_id       uuid REFERENCES task (id),
    done_at         timestamptz,
    done_remark     text,
    cant_do_reason  text,
    closed_at       timestamptz,
    closed_by       uuid,
    reopen_count    integer      NOT NULL DEFAULT 0,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    created_by      uuid,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid,
    version         bigint       NOT NULL DEFAULT 0,
    CONSTRAINT task_priority_chk CHECK (priority IN ('LOW', 'NORMAL', 'HIGH')),
    CONSTRAINT task_status_chk CHECK (status IN ('TODO', 'IN_PROGRESS', 'DONE', 'CANT_DO', 'CLOSED')),
    CONSTRAINT task_sla_chk CHECK (sla_state IN ('GREEN', 'AMBER', 'RED')),
    CONSTRAINT task_tat_chk CHECK (tat_min >= 0),
    CONSTRAINT task_times_chk CHECK (amber_at <= due_at AND due_at <= escalate_at)
);
CREATE INDEX task_assignee_idx ON task (assignee_id, status, due_at);
CREATE INDEX task_assigner_idx ON task (assigner_id, status);
CREATE INDEX task_open_idx ON task (status, due_at) WHERE status IN ('TODO', 'IN_PROGRESS');
CREATE INDEX task_entity_idx ON task (entity_type, entity_id);
CREATE UNIQUE INDEX task_auto_key_uq ON task (auto_key) WHERE auto_key IS NOT NULL;

CREATE TABLE task_checklist_item (
    id          uuid PRIMARY KEY,
    task_id     uuid         NOT NULL REFERENCES task (id),
    position    integer      NOT NULL,
    text        varchar(200) NOT NULL,
    done        boolean      NOT NULL DEFAULT false,
    done_at     timestamptz,
    done_by     uuid
);
CREATE INDEX task_checklist_task_idx ON task_checklist_item (task_id, position);
