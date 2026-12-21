-- Clear only the chat that the caller is leaving; a delayed cleanup from
-- an older screen must not erase a newer active-chat heartbeat.
CREATE OR REPLACE FUNCTION public.clear_my_active_chat(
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
  DELETE FROM public.active_chat_sessions
  WHERE device_id = p_device_id
    AND user_id = v_uid
    AND conversation_id = p_conversation_id;
END;
$function$;
REVOKE ALL ON FUNCTION public.clear_my_active_chat(text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.clear_my_active_chat(text, uuid) TO authenticated;
