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

-- Idempotent receipt RPC: clients cannot forge another user's delivery state.
CREATE OR REPLACE FUNCTION public.acknowledge_messages_delivered(p_message_ids uuid[])
RETURNS void
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $$
DECLARE
    v_uid uuid := (SELECT auth.uid());
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    INSERT INTO public.message_delivery_receipts(message_id, user_id)
    SELECT m.id, v_uid
    FROM public.messages m
    WHERE m.id = ANY(COALESCE(p_message_ids, ARRAY[]::uuid[]))
      AND m.sender_id <> v_uid
      AND private.is_conversation_member(m.conversation_id)
    ON CONFLICT (message_id, user_id) DO NOTHING;
END;
$$;

REVOKE ALL ON FUNCTION public.acknowledge_messages_delivered(uuid[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.acknowledge_messages_delivered(uuid[]) TO authenticated;


-- Make all chat-list inputs available to Supabase Realtime.
-- This keeps previews and the canonical sent/delivered/read state in sync.
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'message_deletions'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.message_deletions;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime'
          AND schemaname = 'public'
          AND tablename = 'message_delivery_receipts'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.message_delivery_receipts;
    END IF;
END $$;
