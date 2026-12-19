ALTER TABLE public.conversations ADD COLUMN IF NOT EXISTS avatar_path text;
INSERT INTO storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
VALUES ('amz-conversation-avatars','amz-conversation-avatars',false,5242880,ARRAY['image/jpeg','image/png','image/webp','image/avif'])
ON CONFLICT (id) DO UPDATE SET public=false,file_size_limit=5242880,allowed_mime_types=EXCLUDED.allowed_mime_types;
DROP POLICY IF EXISTS "Conversation members read group avatars" ON storage.objects;
CREATE POLICY "Conversation members read group avatars" ON storage.objects FOR SELECT TO authenticated USING (
 bucket_id='amz-conversation-avatars' AND EXISTS (
  SELECT 1 FROM public.conversation_members cm
  WHERE cm.conversation_id=((storage.foldername(name))[1])::uuid AND cm.user_id=(SELECT auth.uid())
 )
);
DROP POLICY IF EXISTS "Conversation admins upload group avatars" ON storage.objects;
CREATE POLICY "Conversation admins upload group avatars" ON storage.objects FOR INSERT TO authenticated WITH CHECK (
 bucket_id='amz-conversation-avatars' AND (storage.foldername(name))[2]=(SELECT auth.uid())::text AND EXISTS (
  SELECT 1 FROM public.conversation_members cm
  WHERE cm.conversation_id=((storage.foldername(name))[1])::uuid AND cm.user_id=(SELECT auth.uid()) AND cm.role IN ('owner','admin')
 )
);
DROP POLICY IF EXISTS "Conversation admins delete group avatars" ON storage.objects;
CREATE POLICY "Conversation admins delete group avatars" ON storage.objects FOR DELETE TO authenticated USING (
 bucket_id='amz-conversation-avatars' AND EXISTS (
  SELECT 1 FROM public.conversation_members cm
  WHERE cm.conversation_id=((storage.foldername(name))[1])::uuid AND cm.user_id=(SELECT auth.uid()) AND cm.role IN ('owner','admin')
 )
);
CREATE OR REPLACE FUNCTION public.get_direct_block_state(p_peer_id uuid) RETURNS smallint
LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v_uid uuid := auth.uid();
BEGIN
 IF v_uid IS NULL OR p_peer_id IS NULL OR p_peer_id=v_uid THEN RAISE EXCEPTION 'Invalid user'; END IF;
 RETURN CASE
  WHEN EXISTS (SELECT 1 FROM public.user_blocks b WHERE b.blocker_id=p_peer_id AND b.blocked_id=v_uid) THEN 1
  WHEN EXISTS (SELECT 1 FROM public.user_blocks b WHERE b.blocker_id=v_uid AND b.blocked_id=p_peer_id) THEN 2
  ELSE 0 END;
END; $$;
CREATE OR REPLACE FUNCTION public.transfer_conversation_ownership(p_conversation_id uuid,p_new_owner_id uuid)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v_uid uuid := auth.uid(); v_role text;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT role INTO v_role FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
 IF v_role<>'owner' THEN RAISE EXCEPTION 'Only the owner can transfer ownership'; END IF;
 IF p_new_owner_id=v_uid OR NOT EXISTS (SELECT 1 FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=p_new_owner_id) THEN
  RAISE EXCEPTION 'New owner must be another group member';
 END IF;
 UPDATE public.conversation_members SET role='admin' WHERE conversation_id=p_conversation_id AND user_id=v_uid;
 UPDATE public.conversation_members SET role='owner',admin_permissions='{}'::jsonb WHERE conversation_id=p_conversation_id AND user_id=p_new_owner_id;
 UPDATE public.conversations SET created_by=p_new_owner_id,updated_at=now() WHERE id=p_conversation_id AND conversation_type IN ('group','channel');
 IF NOT FOUND THEN RAISE EXCEPTION 'Conversation not found'; END IF;
END; $$;
CREATE OR REPLACE FUNCTION public.clear_conversation_history_for_me(p_conversation_id uuid)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v_uid uuid := auth.uid(); v_count integer;
BEGIN
 IF v_uid IS NULL OR NOT private.is_conversation_member(p_conversation_id) THEN RAISE EXCEPTION 'Conversation not found'; END IF;
 INSERT INTO public.message_deletions(message_id,user_id) SELECT m.id,v_uid FROM public.messages m WHERE m.conversation_id=p_conversation_id
 ON CONFLICT(message_id,user_id) DO UPDATE SET deleted_at=now();
 GET DIAGNOSTICS v_count = ROW_COUNT; RETURN v_count;
END; $$;
CREATE OR REPLACE FUNCTION public.clear_direct_history_for_everyone(p_conversation_id uuid)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v_uid uuid := auth.uid(); v_count integer;
BEGIN
 IF v_uid IS NULL OR NOT private.is_conversation_member(p_conversation_id)
 OR NOT EXISTS(SELECT 1 FROM public.conversations c WHERE c.id=p_conversation_id AND c.conversation_type='direct') THEN
  RAISE EXCEPTION 'Only members of a private chat can clear it for everyone';
 END IF;
 UPDATE public.messages SET body='این پیام حذف شد',deleted_at=now(),attachment_path=NULL,attachment_name=NULL,attachment_mime=NULL,attachment_size=NULL
 WHERE conversation_id=p_conversation_id AND deleted_at IS NULL;
 GET DIAGNOSTICS v_count = ROW_COUNT; RETURN v_count;
END; $$;
GRANT EXECUTE ON FUNCTION public.get_direct_block_state(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.transfer_conversation_ownership(uuid,uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.clear_conversation_history_for_me(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.clear_direct_history_for_everyone(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.get_direct_block_state(uuid) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.transfer_conversation_ownership(uuid,uuid) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.clear_conversation_history_for_me(uuid) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.clear_direct_history_for_everyone(uuid) FROM PUBLIC,anon;
