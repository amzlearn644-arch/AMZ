-- Add optional reply references without breaking existing messages.
ALTER TABLE messages
    ADD COLUMN IF NOT EXISTS reply_to_message_id UUID
    REFERENCES messages(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS messages_reply_to_idx
    ON messages(reply_to_message_id)
    WHERE reply_to_message_id IS NOT NULL;
