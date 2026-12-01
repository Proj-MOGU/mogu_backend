CREATE TABLE report (
    id uuid PRIMARY KEY,
    reporter_id uuid NOT NULL,
    target_type varchar(255) NOT NULL CHECK (target_type IN ('MEMBER', 'POST', 'GROUP_TRADE', 'CHAT_MESSAGE')),
    target_id uuid NOT NULL,
    reported_member_id uuid NOT NULL,
    reason_code varchar(255) NOT NULL CHECK (reason_code IN ('FRAUD', 'NO_PAYMENT_NO_SHOW', 'PRICE_INFLATION', 'OFF_PLATFORM_DEAL', 'PROHIBITED_ITEM', 'SPAM_AD', 'ABUSIVE_LANGUAGE', 'SEXUAL_HARASSMENT', 'THREAT_STALKING', 'IMPERSONATION', 'INAPPROPRIATE_PROFILE', 'OTHER')),
    detail varchar(1000),
    evidence_snapshot text NOT NULL,
    reported_at timestamptz NOT NULL,
    CONSTRAINT ck_report_not_self CHECK (reporter_id <> reported_member_id),
    CONSTRAINT ck_report_other_detail CHECK (reason_code <> 'OTHER' OR (detail IS NOT NULL AND length(btrim(detail)) > 0))
);
CREATE TABLE report_decision (
    id uuid PRIMARY KEY,
    report_id uuid NOT NULL REFERENCES report(id),
    result varchar(255) NOT NULL CHECK (result IN ('DISMISSED', 'UPHELD')),
    disposition_id uuid,
    operator_id uuid NOT NULL,
    reason varchar(1000) NOT NULL CHECK (length(btrim(reason)) > 0),
    decided_at timestamptz NOT NULL,
    CONSTRAINT uq_report_decision_report UNIQUE (report_id),
    CONSTRAINT ck_report_decision_disposition CHECK (
        (result = 'UPHELD' AND disposition_id IS NOT NULL) OR
        (result = 'DISMISSED' AND disposition_id IS NULL))
);
CREATE TABLE sanction_disposition (
    id uuid PRIMARY KEY,
    member_id uuid NOT NULL,
    type varchar(255) NOT NULL CHECK (type IN ('WARNING', 'SUSPENSION', 'PERMANENT_BAN')),
    duration_days integer,
    starts_at timestamptz NOT NULL,
    ends_at timestamptz,
    reason_code varchar(255) NOT NULL CHECK (reason_code IN ('FRAUD', 'NO_PAYMENT_NO_SHOW', 'PRICE_INFLATION', 'OFF_PLATFORM_DEAL', 'PROHIBITED_ITEM', 'SPAM_AD', 'ABUSIVE_LANGUAGE', 'SEXUAL_HARASSMENT', 'THREAT_STALKING', 'IMPERSONATION', 'INAPPROPRIATE_PROFILE', 'OTHER')),
    detail varchar(1000) NOT NULL CHECK (length(btrim(detail)) > 0),
    operator_id uuid NOT NULL,
    decided_at timestamptz NOT NULL,
    CONSTRAINT ck_sanction_disposition_duration CHECK (
        (type = 'SUSPENSION' AND duration_days IS NOT NULL AND duration_days IN (1, 3, 7, 30)
            AND ends_at IS NOT NULL AND ends_at = starts_at + duration_days * INTERVAL '24 hours') OR
        (type IN ('WARNING', 'PERMANENT_BAN') AND duration_days IS NULL AND ends_at IS NULL)),
    CONSTRAINT ck_sanction_disposition_start CHECK (starts_at = decided_at)
);
CREATE INDEX ix_sanction_disposition_member ON sanction_disposition(member_id);
CREATE TABLE sanction_disposition_report (
    disposition_id uuid NOT NULL REFERENCES sanction_disposition(id),
    report_id uuid NOT NULL REFERENCES report(id),
    PRIMARY KEY (disposition_id, report_id)
);
CREATE TABLE sanction_lift (
    id uuid PRIMARY KEY,
    disposition_id uuid NOT NULL REFERENCES sanction_disposition(id),
    operator_id uuid NOT NULL,
    reason varchar(1000) NOT NULL CHECK (length(btrim(reason)) > 0),
    lifted_at timestamptz NOT NULL,
    CONSTRAINT uq_sanction_lift_disposition UNIQUE (disposition_id)
);
CREATE TABLE sanction_member_state (
    member_id uuid PRIMARY KEY,
    login_blocked_until timestamptz,
    permanently_banned boolean NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT ck_sanction_member_state_block CHECK (NOT permanently_banned OR login_blocked_until IS NULL)
);
