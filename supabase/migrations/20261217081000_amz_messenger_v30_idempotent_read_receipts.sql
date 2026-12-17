-- Read receipt writes must be repeatable without requiring UPDATE policy.
-- last_read_at advances even when users disable read-receipt visibility.

CREATE OR REPLACE FUNCTION public.mark_conversation_read(p_conversation_id uuid)
RETURNS void
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $function$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_now timestamptz := statement_timestamp();
    v_receipts_enabled boolean;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    PERFORM 1
    FROM public.conversation_members cm
    WHERE cm.conversation_id = p_conversation_id
      AND cm.user_id = v_uid;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Conversation membership required';
    END IF;

    UPDATE public.conversation_members
    SET last_read_at = v_now
    WHERE conversation_id = p_conversation_id
      AND user_id = v_uid;

    SELECT p.read_receipts_enabled
    INTO v_receipts_enabled
    FROM public.profiles p
    WHERE p.id = v_uid;

    IF COALESCE(v_receipts_enabled, true) THEN
        INSERT INTO public.message_read_receipts(message_id, user_id, read_at)
        SELECT m.id, v_uid, v_now
        FROM public.messages m
        WHERE m.conversation_id = p_conversation_id
          AND m.sender_id <> v_uid
          AND m.created_at <= v_now
        ON CONFLICT (message_id, user_id) DO NOTHING;
    END IF;
END;
$function$;

REVOKE ALL ON FUNCTION public.mark_conversation_read(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_conversation_read(uuid) TO authenticated;
