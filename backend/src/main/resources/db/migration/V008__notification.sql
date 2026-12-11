-- =============================================================================================
-- V008: alerts pipeline (NTF-01, 03, 04; TRD section 4 and 6.6).
-- One notification row per staff user (the in-app bell) and one outbox row per extra channel (email, desktop
-- web push, Android push), written in the same transaction as the business change; a dispatcher job sends the
-- outbox with retries (1, 5, 15, 60 min). Recipients are staff logins only – investors never get messages (NTF-04).
-- =============================================================================================
CREATE TABLE notification (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES app_user (id),
    event           varchar(40)  NOT NULL,
    title           varchar(200) NOT NULL,
    body            text,
    deep_link       varchar(300),
    entity_type     varchar(40),
    entity_id       uuid,
    dedupe_key      varchar(200),           -- same key for the same user → sent once (daily jobs re-run safely)
    critical        boolean      NOT NULL DEFAULT false,
    read_at         timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX notification_user_idx ON notification (user_id, created_at DESC);
CREATE UNIQUE INDEX notification_dedupe_uq ON notification (user_id, dedupe_key) WHERE dedupe_key IS NOT NULL;

CREATE TABLE notification_outbox (
    id              uuid PRIMARY KEY,
    notification_id uuid         NOT NULL REFERENCES notification (id),
    channel         varchar(10)  NOT NULL,
    status          varchar(10)  NOT NULL DEFAULT 'PENDING',
    attempts        integer      NOT NULL DEFAULT 0,
    next_try_at     timestamptz  NOT NULL DEFAULT now(),
    sent_at         timestamptz,
    last_error      varchar(500),
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT notification_outbox_channel_chk CHECK (channel IN ('EMAIL', 'WEB', 'PUSH')),
    CONSTRAINT notification_outbox_status_chk CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'SKIPPED'))
);
CREATE INDEX notification_outbox_due_idx ON notification_outbox (next_try_at) WHERE status = 'PENDING';

-- Android FCM tokens (POST /devices) and browser Web Push subscriptions (POST /web-push/subscribe).
CREATE TABLE device_token (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES app_user (id),
    token           varchar(400) NOT NULL,
    platform        varchar(10)  NOT NULL DEFAULT 'ANDROID',
    created_at      timestamptz  NOT NULL DEFAULT now(),
    last_seen_at    timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT device_token_uq UNIQUE (token)
);

CREATE TABLE web_push_subscription (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES app_user (id),
    endpoint        varchar(1000) NOT NULL,
    p256dh          varchar(200) NOT NULL,
    auth            varchar(100) NOT NULL,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT web_push_subscription_uq UNIQUE (endpoint)
);

-- A user's choice per event and channel (missing row = on). Critical events ignore "off" (NTF-03).
CREATE TABLE notification_pref (
    id              uuid PRIMARY KEY,
    user_id         uuid         NOT NULL REFERENCES app_user (id),
    event           varchar(40)  NOT NULL,
    channel         varchar(10)  NOT NULL,
    enabled         boolean      NOT NULL,
    CONSTRAINT notification_pref_uq UNIQUE (user_id, event, channel)
);

-- Super Admin: which events also go by email (NTF-03). Missing row = email on.
CREATE TABLE notification_email_event (
    event           varchar(40)  PRIMARY KEY,
    enabled         boolean      NOT NULL,
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    updated_by      uuid
);
