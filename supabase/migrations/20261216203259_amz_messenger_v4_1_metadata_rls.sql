-- v4.1: keep group metadata writes under the conversations table's RLS policy.
-- The RPC remains available to authenticated clients but now runs as SECURITY INVOKER.

GRANT UPDATE (title, description, slow_mode_seconds, updated_at)
ON TABLE public.conversations TO authenticated;

DROP POLICY IF EXISTS "Conversation admins update group metadata" ON public.conversations;
CREATE POLICY "Conversation admins update group metadata"
ON public.conversations
FOR UPDATE
TO authenticated
USING (
  conversation_type IN ('group', 'channel')
  AND EXISTS (
    SELECT 1
    FROM public.conversation_members cm
    WHERE cm.conversation_id = conversations.id
      AND cm.user_id = (SELECT auth.uid())
      AND cm.role IN ('owner', 'admin')
  )
)
WITH CHECK (
  conversation_type IN ('group', 'channel')
  AND EXISTS (
    SELECT 1
    FROM public.conversation_members cm
    WHERE cm.conversation_id = conversations.id
      AND cm.user_id = (SELECT auth.uid())
      AND cm.role IN ('owner', 'admin')
  )
);

CREATE OR REPLACE FUNCTION public.update_conversation_metadata(
  p_conversation_id uuid,
  p_title text,
  p_description text,
  p_slow_mode_seconds integer
)
RETURNS void
LANGUAGE plpgsql
SECURITY INVOKER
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

NOTIFY pgrst, 'reload schema';
