CREATE TABLE auth_operator (
    operator_id UUID        PRIMARY KEY,
    member_id   UUID        NOT NULL UNIQUE REFERENCES auth_account (member_id),
    granted_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    CONSTRAINT ck_auth_operator_revoked_at CHECK (revoked_at IS NULL OR revoked_at >= granted_at)
);
