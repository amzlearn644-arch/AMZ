-- Fix joining public channels without recursive conversation_members RLS checks.
-- The client can only join a channel that is still marked public; auth.uid() is
-- read on the server so a client cannot insert a membership for another user.
CREATE OR REPLACE FUNCTION public.join_public_channel(p_conversation_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
DECLARE
    v_user_id uuid := (SELECT auth.uid());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'برای پیوستن باید وارد حساب شوی.';
    END IF;

    IF NOT EXISTS (
        SELECT 1
        FROM public.conversations c
        WHERE c.id = p_conversation_id
          AND c.conversation_type = 'channel'
          AND c.is_public IS TRUE
    ) THEN
        RAISE EXCEPTION 'این کانال عمومی نیست یا دیگر وجود ندارد.';
    END IF;

    INSERT INTO public.conversation_members (conversation_id, user_id, role, is_archived, joined_via_invite)
    VALUES (p_conversation_id, v_user_id, 'member', false, false)
    ON CONFLICT (conversation_id, user_id)
    DO UPDATE SET is_archived = false;

    RETURN true;
END;
$function$;

REVOKE ALL ON FUNCTION public.join_public_channel(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.join_public_channel(uuid) TO authenticated;

-- The app's private chat-list topic is user-scoped. Without this SELECT policy,
-- the private Realtime channel cannot authorize a session and new conversations
-- are only discovered after leaving and reopening the app.
DROP POLICY IF EXISTS "amz chat-list users can receive realtime" ON realtime.messages;
CREATE POLICY "amz chat-list users can receive realtime"
ON realtime.messages
FOR SELECT
TO authenticated
USING (
    extension = ANY (ARRAY['presence'::text, 'broadcast'::text])
    AND (SELECT realtime.topic()) = 'amz:chat-list:' || (SELECT auth.uid())::text
);
