CREATE TABLE chat_room (
    id uuid PRIMARY KEY,
    group_id uuid NOT NULL UNIQUE,
    status varchar NOT NULL CHECK (status IN ('OPEN', 'CLOSED')),
    last_seq bigint NOT NULL DEFAULT 0 CHECK (last_seq >= 0),
    created_at timestamptz NOT NULL,
    closed_at timestamptz,
    CHECK ((status = 'CLOSED' AND closed_at IS NOT NULL) OR (status = 'OPEN' AND closed_at IS NULL))
);

CREATE TABLE chat_room_member (
    id uuid PRIMARY KEY,
    room_id uuid NOT NULL REFERENCES chat_room (id),
    member_id uuid NOT NULL,
    first_visible_seq bigint NOT NULL,
    joined_at timestamptz NOT NULL,
    left_at timestamptz
);
CREATE UNIQUE INDEX uq_chat_room_member_active ON chat_room_member (room_id, member_id) WHERE left_at IS NULL;
CREATE INDEX ix_chat_room_member_active_member ON chat_room_member (member_id) WHERE left_at IS NULL;

CREATE TABLE chat_message (
    id uuid PRIMARY KEY,
    room_id uuid NOT NULL REFERENCES chat_room (id),
    seq bigint NOT NULL,
    sender_id uuid,
    type varchar NOT NULL CHECK (type IN ('TEXT', 'IMAGE', 'SYSTEM')),
    content text,
    client_message_key uuid,
    sent_at timestamptz NOT NULL,
    UNIQUE (room_id, seq),
    UNIQUE (room_id, sender_id, client_message_key),
    CHECK (type = 'SYSTEM' OR (sender_id IS NOT NULL AND client_message_key IS NOT NULL)),
    CHECK (type <> 'TEXT' OR (content IS NOT NULL AND char_length(content) BETWEEN 1 AND 1000))
);
