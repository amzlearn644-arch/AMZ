CREATE OR REPLACE FUNCTION public.set_conversation_invite_approval(p_conversation_id uuid,p_enabled boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_invites') THEN RAISE EXCEPTION 'Invite management permission required'; END IF;
 UPDATE public.conversations SET requires_invite_approval=coalesce(p_enabled,false),updated_at=now() WHERE id=p_conversation_id;
END $$;

CREATE OR REPLACE FUNCTION public.get_pending_join_requests(p_conversation_id uuid)
RETURNS TABLE(id uuid,user_id uuid,created_at timestamptz)
LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 IF (SELECT auth.uid()) IS NULL OR NOT private.has_conversation_permission(p_conversation_id,'manage_members') THEN
  RAISE EXCEPTION 'Member management permission required';
 END IF;
 RETURN QUERY SELECT r.id,r.user_id,r.created_at FROM public.conversation_join_requests r
 WHERE r.conversation_id=p_conversation_id AND r.status='pending' ORDER BY r.created_at;
END $$;

CREATE OR REPLACE FUNCTION public.review_conversation_join_request(p_request_id uuid,p_approve boolean)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_req public.conversation_join_requests%ROWTYPE;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT * INTO v_req FROM public.conversation_join_requests WHERE id=p_request_id FOR UPDATE;
 IF NOT FOUND THEN RETURN false; END IF;
 IF NOT private.has_conversation_permission(v_req.conversation_id,'manage_members') THEN RAISE EXCEPTION 'Member management permission required'; END IF;
 IF v_req.status<>'pending' THEN RETURN false; END IF;
 UPDATE public.conversation_join_requests SET status=CASE WHEN p_approve THEN 'approved' ELSE 'rejected' END,reviewed_at=now(),reviewed_by=v_uid WHERE id=p_request_id;
 IF p_approve THEN
  INSERT INTO public.conversation_members(conversation_id,user_id,role,joined_via_invite)
  VALUES(v_req.conversation_id,v_req.user_id,'member',true) ON CONFLICT(conversation_id,user_id) DO NOTHING;
  UPDATE public.conversations SET invite_uses=invite_uses+1 WHERE id=v_req.conversation_id;
 END IF;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,target_user_id,action,details)
 VALUES(v_req.conversation_id,v_uid,v_req.user_id,CASE WHEN p_approve THEN 'invite_approved' ELSE 'invite_rejected' END,jsonb_build_object('request_id',p_request_id));
 RETURN true;
END $$;
