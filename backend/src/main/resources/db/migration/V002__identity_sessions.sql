-- V002: refresh token details for AUTH-04 (web idle timeout, client type) and rotation tracking.
ALTER TABLE refresh_token
    ADD COLUMN client_type  varchar(10) NOT NULL DEFAULT 'MOBILE',
    ADD COLUMN last_used_at timestamptz NOT NULL DEFAULT now(),
    ADD COLUMN replaced_by  uuid,
    ADD CONSTRAINT refresh_token_client_type_chk CHECK (client_type IN ('WEB', 'MOBILE'));

CREATE INDEX trusted_device_user_idx ON trusted_device (user_id);
