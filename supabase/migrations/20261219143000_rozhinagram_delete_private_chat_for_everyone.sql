CREATE OR REPLACE FUNCTION public.delete_direct_chat_for_everyone(p_conversation_id uuid)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path=''
AS $$
DECLARE v_uid uuid := auth.uid();
DECLARE v_type text;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

  SELECT c.conversation_type INTO v_type
  FROM public.conversations c
  WHERE c.id=p_conversation_id
    AND EXISTS (
      SELECT 1 FROM public.conversation_members cm
      WHERE cm.conversation_id=c.id AND cm.user_id=v_uid
    )
  FOR UPDATE;

  IF v_type IS DISTINCT FROM 'direct' THEN
    RAISE EXCEPTION 'Only members of a private chat can delete it for everyone';
  END IF;

  DELETE FROM storage.objects o
  USING public.messages m
  WHERE m.conversation_id=p_conversation_id
    AND m.attachment_path IS NOT NULL
    AND o.bucket_id='amz-chat-files'
    AND o.name=m.attachment_path;

  DELETE FROM public.conversations WHERE id=p_conversation_id;
END;
$$;

GRANT EXECUTE ON FUNCTION public.delete_direct_chat_for_everyone(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.delete_direct_chat_for_everyone(uuid) FROM PUBLIC,anon;
