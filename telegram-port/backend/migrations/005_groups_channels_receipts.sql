-- Expand the isolated Rozhinagram backend beyond direct chats.
ALTER TABLE chats DROP CONSTRAINT IF EXISTS chats_kind_check;
ALTER TABLE chats ADD CONSTRAINT chats_kind_check CHECK (kind IN ('direct','group','channel'));
ALTER TABLE chats ADD COLUMN IF NOT EXISTS title VARCHAR(128);
ALTER TABLE chats ADD COLUMN IF NOT EXISTS description VARCHAR(500);
ALTER TABLE chats ADD COLUMN IF NOT EXISTS owner_id UUID REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE chats ADD COLUMN IF NOT EXISTS is_public BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE chats ADD COLUMN IF NOT EXISTS public_username VARCHAR(32);
CREATE UNIQUE INDEX IF NOT EXISTS chats_public_username_idx
    ON chats(public_username) WHERE public_username IS NOT NULL;

ALTER TABLE chat_members ADD COLUMN IF NOT EXISTS role TEXT NOT NULL DEFAULT 'member';
ALTER TABLE chat_members DROP CONSTRAINT IF EXISTS chat_members_role_check;
ALTER TABLE chat_members ADD CONSTRAINT chat_members_role_check
    CHECK (role IN ('owner','admin','member','subscriber'));

ALTER TABLE messages ADD COLUMN IF NOT EXISTS edited_at TIMESTAMPTZ;
ALTER TABLE messages ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;
ALTER TABLE messages ADD COLUMN IF NOT EXISTS client_nonce UUID;
CREATE UNIQUE INDEX IF NOT EXISTS messages_sender_nonce_idx
    ON messages(sender_id, client_nonce) WHERE client_nonce IS NOT NULL;

CREATE TABLE IF NOT EXISTS message_receipts (
    message_id UUID NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    delivered_at TIMESTAMPTZ,
    read_at TIMESTAMPTZ,
    PRIMARY KEY(message_id,user_id)
);
CREATE INDEX IF NOT EXISTS message_receipts_user_idx ON message_receipts(user_id,read_at);

CREATE INDEX IF NOT EXISTS chats_public_discovery_idx
    ON chats(kind, is_public, title) WHERE is_public = TRUE;
