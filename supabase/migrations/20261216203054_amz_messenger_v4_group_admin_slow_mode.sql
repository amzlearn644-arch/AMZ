-- AMZ Messenger v0.4.0: group/channel metadata administration and server-enforced slow mode.

CREATE OR REPLACE FUNCTION public.update_conversation_metadata(
  p_conversation_id uuid,
  p_title text,
  p_description text,
  p_slow_mode_seconds integer
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
DECLARE
  v_role text;
  v_type text;
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'Authentication required';
  END IF;

  SELECT cm.role, c.conversation_type
    INTO v_role, v_type
  FROM public.conversation_members cm
  JOIN public.conversations c ON c.id = cm.conversation_id
  WHERE cm.conversation_id = p_conversation_id
    AND cm.user_id = auth.uid();

  IF COALESCE(v_role, '') NOT IN ('owner', 'admin') THEN
    RAISE EXCEPTION 'Administrator permission required';
  END IF;
  IF v_type NOT IN ('group', 'channel') THEN
    RAISE EXCEPTION 'Only groups and channels can be edited';
  END IF;
  IF p_title IS NULL OR pg_catalog.length(pg_catalog.btrim(p_title)) NOT BETWEEN 2 AND 60 THEN
    RAISE EXCEPTION 'Title must be between 2 and 60 characters';
  END IF;
  IF pg_catalog.length(COALESCE(p_description, '')) > 500 THEN
    RAISE EXCEPTION 'Description is too long';
  END IF;
  IF p_slow_mode_seconds IS NULL OR p_slow_mode_seconds NOT BETWEEN 0 AND 3600 THEN
    RAISE EXCEPTION 'Slow mode must be between 0 and 3600 seconds';
  END IF;

  UPDATE public.conversations
  SET title = pg_catalog.btrim(p_title),
      description = pg_catalog.btrim(COALESCE(p_description, '')),
      slow_mode_seconds = p_slow_mode_seconds,
      updated_at = pg_catalog.now()
  WHERE id = p_conversation_id;
END;
$function$;

REVOKE ALL ON FUNCTION public.update_conversation_metadata(uuid, text, text, integer) FROM PUBLIC;
REVOKE ALL ON FUNCTION public.update_conversation_metadata(uuid, text, text, integer) FROM anon;
GRANT EXECUTE ON FUNCTION public.update_conversation_metadata(uuid, text, text, integer) TO authenticated;

CREATE OR REPLACE FUNCTION private.enforce_conversation_slow_mode()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
DECLARE
  v_seconds integer;
  v_role text;
  v_last_message_at timestamptz;
  v_wait_seconds integer;
BEGIN
  SELECT c.slow_mode_seconds, cm.role
    INTO v_seconds, v_role
  FROM public.conversations c
  JOIN public.conversation_members cm
    ON cm.conversation_id = c.id
   AND cm.user_id = NEW.sender_id
  WHERE c.id = NEW.conversation_id;

  -- Slow mode does not delay owners or admins.
  IF COALESCE(v_seconds, 0) <= 0 OR COALESCE(v_role, '') IN ('owner', 'admin') THEN
    RETURN NEW;
  END IF;

  -- Serialize simultaneous sends from the same member to avoid bypass races.
  PERFORM pg_catalog.pg_advisory_xact_lock(
    pg_catalog.hashtextextended(NEW.conversation_id::text || ':' || NEW.sender_id::text, 0)
  );

  SELECT pg_catalog.max(m.created_at)
    INTO v_last_message_at
  FROM public.messages m
  WHERE m.conversation_id = NEW.conversation_id
    AND m.sender_id = NEW.sender_id
    AND m.deleted_at IS NULL;

  IF v_last_message_at IS NOT NULL
     AND pg_catalog.statement_timestamp() < v_last_message_at + pg_catalog.make_interval(secs => v_seconds::double precision) THEN
    v_wait_seconds := pg_catalog.ceil(
      extract(epoch FROM (
        v_last_message_at + pg_catalog.make_interval(secs => v_seconds::double precision)
        - pg_catalog.statement_timestamp()
      ))
    )::integer;
    IF v_wait_seconds < 1 THEN
      v_wait_seconds := 1;
    END IF;
    RAISE EXCEPTION 'برای ارسال پیام بعدی % ثانیه صبر کن.', v_wait_seconds
      USING ERRCODE = 'check_violation';
  END IF;

  RETURN NEW;
END;
$function$;

REVOKE ALL ON FUNCTION private.enforce_conversation_slow_mode() FROM PUBLIC;
REVOKE ALL ON FUNCTION private.enforce_conversation_slow_mode() FROM anon;
REVOKE ALL ON FUNCTION private.enforce_conversation_slow_mode() FROM authenticated;

DROP TRIGGER IF EXISTS messages_enforce_slow_mode ON public.messages;
CREATE TRIGGER messages_enforce_slow_mode
BEFORE INSERT ON public.messages
FOR EACH ROW
EXECUTE FUNCTION private.enforce_conversation_slow_mode();

NOTIFY pgrst, 'reload schema';
