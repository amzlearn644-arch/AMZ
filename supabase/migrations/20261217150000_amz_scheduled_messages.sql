-- Server-side scheduled text messages. pg_cron dispatches due rows even when
-- the sender's phone is offline or the app is closed.
CREATE TABLE IF NOT EXISTS public.scheduled_messages (
  id uuid PRIMARY KEY,
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  sender_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  body text NOT NULL CHECK (char_length(btrim(body)) BETWEEN 1 AND 10000),
  reply_to uuid NULL REFERENCES public.messages(id) ON DELETE SET NULL,
  expires_in_seconds bigint NULL CHECK (expires_in_seconds IS NULL OR expires_in_seconds BETWEEN 1 AND 2592000),
  send_at timestamptz NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  sent_at timestamptz NULL,
  cancelled_at timestamptz NULL
);

CREATE INDEX IF NOT EXISTS scheduled_messages_due_idx
  ON public.scheduled_messages (send_at)
  WHERE sent_at IS NULL AND cancelled_at IS NULL;
CREATE INDEX IF NOT EXISTS scheduled_messages_sender_idx
  ON public.scheduled_messages (sender_id, send_at DESC);

ALTER TABLE public.scheduled_messages ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "users can view own scheduled messages" ON public.scheduled_messages;
CREATE POLICY "users can view own scheduled messages"
  ON public.scheduled_messages FOR SELECT TO authenticated
  USING (sender_id = (SELECT auth.uid()));

DROP POLICY IF EXISTS "users can cancel own scheduled messages" ON public.scheduled_messages;
CREATE POLICY "users can cancel own scheduled messages"
  ON public.scheduled_messages FOR UPDATE TO authenticated
  USING (sender_id = (SELECT auth.uid()) AND sent_at IS NULL)
  WITH CHECK (sender_id = (SELECT auth.uid()) AND sent_at IS NULL);

REVOKE ALL ON public.scheduled_messages FROM anon, authenticated;
GRANT SELECT, UPDATE ON public.scheduled_messages TO authenticated;

CREATE OR REPLACE FUNCTION public.schedule_message(
  p_id uuid,
  p_conversation_id uuid,
  p_body text,
  p_send_at timestamptz,
  p_reply_to uuid DEFAULT NULL,
  p_expires_in_seconds bigint DEFAULT NULL
) RETURNS uuid
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE v_user uuid := auth.uid();
BEGIN
  IF v_user IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF p_send_at <= now() OR p_send_at > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Scheduled time must be within the next 30 days';
  END IF;
  IF char_length(btrim(p_body)) NOT BETWEEN 1 AND 10000 THEN
    RAISE EXCEPTION 'Invalid message body';
  END IF;
  IF p_expires_in_seconds IS NOT NULL AND p_expires_in_seconds NOT BETWEEN 1 AND 2592000 THEN
    RAISE EXCEPTION 'Invalid expiration duration';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM public.conversation_members cm
    WHERE cm.conversation_id = p_conversation_id AND cm.user_id = v_user
  ) THEN RAISE EXCEPTION 'Not a conversation member'; END IF;

  INSERT INTO public.scheduled_messages(id, conversation_id, sender_id, body, reply_to, expires_in_seconds, send_at)
  VALUES (p_id, p_conversation_id, v_user, btrim(p_body), p_reply_to, p_expires_in_seconds, p_send_at)
  ON CONFLICT (id) DO NOTHING;
  RETURN p_id;
END;
$$;

REVOKE ALL ON FUNCTION public.schedule_message(uuid, uuid, text, timestamptz, uuid, bigint) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.schedule_message(uuid, uuid, text, timestamptz, uuid, bigint) TO authenticated;

CREATE OR REPLACE FUNCTION public.dispatch_scheduled_messages()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE v_count integer := 0;
BEGIN
  WITH due AS (
    SELECT sm.*
    FROM public.scheduled_messages sm
    WHERE sm.send_at <= now()
      AND sm.sent_at IS NULL
      AND sm.cancelled_at IS NULL
    ORDER BY sm.send_at
    FOR UPDATE SKIP LOCKED
    LIMIT 200
  ), inserted AS (
    INSERT INTO public.messages(id, conversation_id, sender_id, body, reply_to, expires_at)
    SELECT d.id, d.conversation_id, d.sender_id, d.body, d.reply_to,
      CASE WHEN d.expires_in_seconds IS NULL THEN NULL
           ELSE now() + make_interval(secs => d.expires_in_seconds::double precision) END
    FROM due d
    ON CONFLICT (id) DO NOTHING
    RETURNING id
  )
  UPDATE public.scheduled_messages sm
  SET sent_at = now()
  FROM due d
  WHERE sm.id = d.id;
  GET DIAGNOSTICS v_count = ROW_COUNT;
  RETURN v_count;
END;
$$;

REVOKE ALL ON FUNCTION public.dispatch_scheduled_messages() FROM PUBLIC, anon, authenticated;

DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM cron.job WHERE jobname = 'amz-dispatch-scheduled-messages') THEN
    PERFORM cron.schedule(
      'amz-dispatch-scheduled-messages',
      '* * * * *',
      'SELECT public.dispatch_scheduled_messages();'
    );
  END IF;
END $$;
