CREATE OR REPLACE FUNCTION public.set_my_active_chat(p_device_id text, p_conversation_id uuid)
RETURNS void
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
  WHERE public.active_chat_sessions.user_id = v_uid;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Device id is already registered to another account';
  END IF;
END;
$function$;
