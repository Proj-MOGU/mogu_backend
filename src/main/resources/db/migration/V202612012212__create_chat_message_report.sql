CREATE TABLE chat_message_report (
    id uuid PRIMARY KEY,
    report_id uuid NOT NULL UNIQUE,
    message_id uuid NOT NULL REFERENCES chat_message (id),
    reporter_id uuid NOT NULL,
    status varchar NOT NULL CHECK (status IN ('REPORTED', 'DISMISSED', 'UPHELD')),
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);
CREATE INDEX ix_chat_message_report_message_reporter ON chat_message_report (message_id, reporter_id);

ALTER TABLE chat_message ADD COLUMN hidden_for_all boolean NOT NULL DEFAULT false;
