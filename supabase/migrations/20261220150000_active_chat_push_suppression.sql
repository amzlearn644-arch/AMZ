-- Per-installation active-chat state lets the push function avoid sending
-- notifications to the device that is already displaying that conversation.
CREATE TABLE IF NOT EXISTS public.active_chat_sessions (
  device_id text PRIMARY KEY,
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS active_chat_sessions_conversation_idx
  ON public.active_chat_sessions (conversation_id, updated_at);
ALTER TABLE public.active_chat_sessions ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON TABLE public.active_chat_sessions FROM anon, authenticated;
GRANT SELECT ON TABLE public.active_chat_sessions TO service_role;

CREATE OR REPLACE FUNCTION public.set_my_active_chat(
  p_device_id text,
  p_conversation_id uuid
) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required';
  END IF;
  IF p_device_id IS NULL OR length(p_device_id) NOT BETWEEN 8 AND 128 THEN
    RAISE EXCEPTION 'Invalid device id';
  END IF;

  IF p_conversation_id IS NULL THEN
    DELETE FROM public.active_chat_sessions
    WHERE device_id = p_device_id AND user_id = v_uid;
    RETURN;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM public.conversation_members cm
    WHERE cm.conversation_id = p_conversation_id AND cm.user_id = v_uid
  ) THEN
    RAISE EXCEPTION 'Not a conversation member';
  END IF;

  INSERT INTO public.active_chat_sessions(device_id, user_id, conversation_id, updated_at)
  VALUES (p_device_id, v_uid, p_conversation_id, now())
  ON CONFLICT (device_id) DO UPDATE
  SET user_id = EXCLUDED.user_id,
      conversation_id = EXCLUDED.conversation_id,
      updated_at = now()
  WHERE public.active_chat_sessions.user_id = v_uid
     OR public.active_chat_sessions.user_id IS DISTINCT FROM v_uid;
END;
$function$;
REVOKE ALL ON FUNCTION public.set_my_active_chat(text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_my_active_chat(text, uuid) TO authenticated;
