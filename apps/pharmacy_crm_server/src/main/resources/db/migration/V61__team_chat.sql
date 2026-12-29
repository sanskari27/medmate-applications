-- Internal chat for MedMate admins and the staff they create.

CREATE TABLE team_chat_thread (
    id UUID PRIMARY KEY,
    kind TEXT NOT NULL,
    name TEXT,
    direct_low UUID REFERENCES account (id),
    direct_high UUID REFERENCES account (id),
    created_by UUID REFERENCES account (id),
    created_at TIMESTAMPTZ NOT NULL,
    last_message_at TIMESTAMPTZ,
    CONSTRAINT team_chat_thread_kind CHECK (kind IN ('team', 'direct', 'group')),
    CONSTRAINT team_chat_thread_direct CHECK (
        (kind = 'direct' AND direct_low IS NOT NULL AND direct_high IS NOT NULL AND direct_low < direct_high)
        OR (kind <> 'direct' AND direct_low IS NULL AND direct_high IS NULL)
    ),
    CONSTRAINT team_chat_thread_group_name CHECK (
        (kind = 'group' AND name IS NOT NULL AND char_length(name) BETWEEN 1 AND 80)
        OR (kind <> 'group' AND name IS NULL)
    )
);

CREATE UNIQUE INDEX team_chat_thread_direct_pair ON team_chat_thread (direct_low, direct_high)
    WHERE kind = 'direct';

CREATE UNIQUE INDEX team_chat_thread_one_team ON team_chat_thread (kind) WHERE kind = 'team';

INSERT INTO team_chat_thread (id, kind, created_at)
VALUES ('00000000-0000-4000-8000-00000000c4a7', 'team', TIMESTAMPTZ '2026-12-29 00:00:00+05:30');

CREATE TABLE team_chat_member (
    id UUID PRIMARY KEY,
    thread_id UUID NOT NULL REFERENCES team_chat_thread (id) ON DELETE CASCADE,
    account_id UUID NOT NULL REFERENCES account (id),
    joined_at TIMESTAMPTZ NOT NULL,
    last_read_at TIMESTAMPTZ,
    CONSTRAINT team_chat_member_once UNIQUE (thread_id, account_id)
);

CREATE INDEX team_chat_member_account ON team_chat_member (account_id, thread_id);

CREATE TABLE team_chat_message (
    id UUID PRIMARY KEY,
    thread_id UUID NOT NULL REFERENCES team_chat_thread (id) ON DELETE CASCADE,
    author_id UUID NOT NULL REFERENCES account (id),
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    edited_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    file_name TEXT,
    file_type TEXT,
    file_bytes BYTEA,
    CONSTRAINT team_chat_message_body CHECK (char_length(body) <= 4000),
    CONSTRAINT team_chat_message_file CHECK (
        (file_name IS NULL AND file_type IS NULL AND file_bytes IS NULL)
        OR (
            file_name IS NOT NULL
            AND file_type IS NOT NULL
            AND file_bytes IS NOT NULL
            AND octet_length(file_bytes) BETWEEN 1 AND 10485760
        )
    ),
    CONSTRAINT team_chat_message_content CHECK (
        deleted_at IS NOT NULL
        OR char_length(body) > 0
        OR file_bytes IS NOT NULL
    )
);

CREATE INDEX team_chat_message_thread ON team_chat_message (thread_id, created_at, id);

CREATE TABLE team_chat_receipt (
    id UUID PRIMARY KEY,
    message_id UUID NOT NULL REFERENCES team_chat_message (id) ON DELETE CASCADE,
    account_id UUID NOT NULL REFERENCES account (id),
    read_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT team_chat_receipt_once UNIQUE (message_id, account_id)
);
