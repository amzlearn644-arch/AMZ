CREATE OR REPLACE FUNCTION public.get_conversation_analytics(p_conversation_id uuid)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_type text; v_result jsonb;
BEGIN
 IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_info') THEN RAISE EXCEPTION 'Analytics permission required'; END IF;
 SELECT conversation_type INTO v_type FROM public.conversations WHERE id=p_conversation_id;
 IF v_type<>'channel' THEN RAISE EXCEPTION 'Analytics are available for channels only'; END IF;
 SELECT jsonb_build_object(
  'members',(SELECT count(*) FROM public.conversation_members WHERE conversation_id=p_conversation_id),
  'messages',(SELECT count(*) FROM public.messages WHERE conversation_id=p_conversation_id AND (expires_at IS NULL OR expires_at>now())),
  'read_receipts',(SELECT count(*) FROM public.message_read_receipts r JOIN public.messages m ON m.id=r.message_id WHERE m.conversation_id=p_conversation_id),
  'unique_readers',(SELECT count(DISTINCT r.user_id) FROM public.message_read_receipts r JOIN public.messages m ON m.id=r.message_id WHERE m.conversation_id=p_conversation_id),
  'active_members_7d',(SELECT count(*) FROM public.conversation_members cm JOIN public.profiles p ON p.id=cm.user_id WHERE cm.conversation_id=p_conversation_id AND p.last_seen_at>now()-interval '7 days')
 ) INTO v_result;
 RETURN v_result;
END $$;
GRANT EXECUTE ON FUNCTION public.get_conversation_analytics(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.get_conversation_analytics(uuid) FROM PUBLIC,anon;
