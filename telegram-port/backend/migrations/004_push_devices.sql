CREATE TABLE IF NOT EXISTS push_devices (
    device_token VARCHAR(256) PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    active_chat_id UUID REFERENCES chats(id) ON DELETE SET NULL,
    last_active_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS push_devices_user_id_idx ON push_devices(user_id);
CREATE INDEX IF NOT EXISTS push_devices_active_chat_idx
    ON push_devices(active_chat_id, last_active_at)
    WHERE active_chat_id IS NOT NULL;
