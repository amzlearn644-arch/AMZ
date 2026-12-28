CREATE TABLE IF NOT EXISTS chat_invites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    chat_id UUID NOT NULL REFERENCES chats(id) ON DELETE CASCADE,
    invite_code TEXT NOT NULL UNIQUE,
    created_by UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ,
    max_uses INTEGER,
    uses_count INTEGER NOT NULL DEFAULT 0,
    CHECK (max_uses IS NULL OR max_uses > 0),
    CHECK (uses_count >= 0)
);
CREATE INDEX IF NOT EXISTS chat_invites_chat_idx ON chat_invites(chat_id);
