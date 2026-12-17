-- AMZ Messenger v0.6.2: explicitly grant the signed-in role access to
-- personal chat folders while RLS continues to enforce row ownership.
GRANT SELECT, INSERT, UPDATE, DELETE
ON TABLE public.user_chat_folders
TO authenticated;

-- Delivery is a separate state from read receipts. A recipient can acknowledge
-- a message as delivered without marking it as read.
CREATE TABLE IF NOT EXISTS public.message_delivery_receipts (
    message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    delivered_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (message_id, user_id)
);

CREATE INDEX IF NOT EXISTS message_delivery_receipts_message_idx
    ON public.message_delivery_receipts(message_id);

ALTER TABLE public.message_delivery_receipts ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Senders view delivery receipts for their messages"
    ON public.message_delivery_receipts;
CREATE POLICY "Senders view delivery receipts for their messages"
    ON public.message_delivery_receipts
    FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.messages m
            WHERE m.id = message_delivery_receipts.message_id
              AND m.sender_id = (SELECT auth.uid())
              AND private.is_conversation_member(m.conversation_id)
        )
    );

DROP POLICY IF EXISTS "Recipients add their own delivery receipts"
    ON public.message_delivery_receipts;
CREATE POLICY "Recipients add their own delivery receipts"
    ON public.message_delivery_receipts
    FOR INSERT TO authenticated
    WITH CHECK (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.messages m
            WHERE m.id = message_delivery_receipts.message_id
              AND m.sender_id <> (SELECT auth.uid())
              AND private.is_conversation_member(m.conversation_id)
        )
    );

REVOKE ALL ON TABLE public.message_delivery_receipts FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT ON TABLE public.message_delivery_receipts TO authenticated;

NOTIFY pgrst, 'reload schema';
