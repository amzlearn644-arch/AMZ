CREATE OR REPLACE FUNCTION public.delete_direct_chat_for_me(p_conversation_id uuid)
RETURNS void
LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid := auth.uid();
DECLARE v_type text;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  SELECT conversation_type INTO v_type FROM public.conversations WHERE id=p_conversation_id;
  IF v_type IS DISTINCT FROM 'direct' THEN RAISE EXCEPTION 'This operation is only available for private chats'; END IF;
  IF NOT EXISTS (SELECT 1 FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid) THEN
    RAISE EXCEPTION 'Conversation not found';
  END IF;
  DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
  IF NOT EXISTS (SELECT 1 FROM public.conversation_members WHERE conversation_id=p_conversation_id) THEN
    DELETE FROM public.conversations WHERE id=p_conversation_id;
  END IF;
END;
$$;
GRANT EXECUTE ON FUNCTION public.delete_direct_chat_for_me(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.delete_direct_chat_for_me(uuid) FROM PUBLIC,anon;
