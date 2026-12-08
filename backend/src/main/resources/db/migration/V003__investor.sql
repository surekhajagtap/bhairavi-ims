-- =============================================================================================
-- V003: investors (INVR-01, 02, 03, 05, 06). TRD section 4.
-- Aadhaar, PAN and bank account number are AES-256-GCM ciphertext ("v1:..."), never plain text (NFR-04).
-- mobile_hash / pan_hash are HMAC-SHA256 lookup hashes for the duplicate warning (INVR-02, ADR-003).
-- Documents (Aadhaar, PAN, photo, ...) live in stored_file with entity_type = 'INVESTOR' (INVR-03).
-- =============================================================================================
CREATE TABLE investor (
    id                          uuid PRIMARY KEY,
    customer_no                 varchar(20)  NOT NULL,
    name_en                     varchar(160) NOT NULL,
    name_mr                     varchar(160),
    mobile                      varchar(10)  NOT NULL,
    mobile_hash                 varchar(64)  NOT NULL,
    email                       varchar(254),
    address                     text,
    dob                         date,
    anniversary                 date,
    aadhaar_enc                 text,
    pan_enc                     text,
    pan_hash                    varchar(64),
    bank_account_enc            text,
    ifsc                        varchar(11),
    upi_id                      varchar(100),
    nominee_json                jsonb        NOT NULL DEFAULT '[]'::jsonb,
    consent_signature_file_id   uuid REFERENCES stored_file (id),   -- INVR-04, R2
    consent_at                  timestamptz,                        -- INVR-04, R2
    created_at                  timestamptz  NOT NULL DEFAULT now(),
    created_by                  uuid,
    updated_at                  timestamptz  NOT NULL DEFAULT now(),
    updated_by                  uuid,
    version                     bigint       NOT NULL DEFAULT 0,
    deleted_at                  timestamptz,
    CONSTRAINT investor_customer_no_uq UNIQUE (customer_no),
    CONSTRAINT investor_mobile_chk CHECK (mobile ~ '^[6-9][0-9]{9}$'),
    CONSTRAINT investor_ifsc_chk CHECK (ifsc IS NULL OR ifsc ~ '^[A-Z]{4}0[A-Z0-9]{6}$'),
    CONSTRAINT investor_nominee_array_chk CHECK (jsonb_typeof(nominee_json) = 'array')
);

-- Duplicate warning looks up by hash (not unique: a duplicate is a warning, not an error).
CREATE INDEX investor_mobile_hash_idx ON investor (mobile_hash) WHERE deleted_at IS NULL;
CREATE INDEX investor_pan_hash_idx ON investor (pan_hash) WHERE deleted_at IS NULL AND pan_hash IS NOT NULL;
-- Data scope OWN / TEAM filters on the creator.
CREATE INDEX investor_created_by_idx ON investor (created_by) WHERE deleted_at IS NULL;
CREATE INDEX investor_name_idx ON investor (lower(name_en)) WHERE deleted_at IS NULL;
