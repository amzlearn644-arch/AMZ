-- v4.2: deleted messages still count toward the slow-mode interval.
-- This prevents a member from deleting their latest message to bypass the delay.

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

  IF COALESCE(v_seconds, 0) <= 0 OR COALESCE(v_role, '') IN ('owner', 'admin') THEN
    RETURN NEW;
  END IF;

  PERFORM pg_catalog.pg_advisory_xact_lock(
    pg_catalog.hashtextextended(NEW.conversation_id::text || ':' || NEW.sender_id::text, 0)
  );

  SELECT pg_catalog.max(m.created_at)
    INTO v_last_message_at
  FROM public.messages m
  WHERE m.conversation_id = NEW.conversation_id
    AND m.sender_id = NEW.sender_id;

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
