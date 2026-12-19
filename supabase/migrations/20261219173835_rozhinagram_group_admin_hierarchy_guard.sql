-- Prevent a group administrator from removing or otherwise managing another administrator.
CREATE OR REPLACE FUNCTION public.manage_conversation_member(p_conversation_id uuid, p_user_id uuid, p_action text, p_role text DEFAULT 'member'::text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
 v_uid uuid := (SELECT auth.uid());
 v_type text;
 v_actor_role text;
 v_target_role text;
 v_owner uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

 SELECT c.conversation_type,c.created_by,cm.role
 INTO v_type,v_owner,v_actor_role
 FROM public.conversations c
 LEFT JOIN public.conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=v_uid
 WHERE c.id=p_conversation_id;

 IF v_actor_role IS NULL THEN RAISE EXCEPTION 'Not a conversation member'; END IF;

 IF p_action='leave' AND p_user_id=v_uid THEN
   IF v_actor_role='owner' THEN RAISE EXCEPTION 'Transfer ownership before leaving'; END IF;
   DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
   RETURN;
 END IF;

 SELECT role INTO v_target_role FROM public.conversation_members
 WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 IF v_target_role IS NULL THEN RAISE EXCEPTION 'Member not found'; END IF;
 IF v_target_role='owner' THEN RAISE EXCEPTION 'The owner cannot be removed or demoted'; END IF;

 IF v_type='channel' THEN
   IF v_actor_role<>'owner' OR v_owner<>v_uid OR p_action<>'remove' THEN
     RAISE EXCEPTION 'Only the channel owner can remove subscribers';
   END IF;
   IF v_target_role<>'member' THEN RAISE EXCEPTION 'Channels do not have administrators'; END IF;
   DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
   RETURN;
 END IF;

 IF v_type<>'group' THEN RAISE EXCEPTION 'Member management is only available in groups'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_members') THEN
   RAISE EXCEPTION 'Member management permission required';
 END IF;
 IF v_actor_role='admin' AND v_target_role='admin' THEN
   RAISE EXCEPTION 'Administrators cannot remove or manage other administrators';
 END IF;

 IF p_action='remove' THEN
   DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 ELSIF p_action='promote' THEN
   IF v_actor_role<>'owner' OR p_role NOT IN ('admin','member') THEN
     RAISE EXCEPTION 'Only the owner can change administrator roles';
   END IF;
   UPDATE public.conversation_members
   SET role=p_role,admin_permissions=CASE WHEN p_role='member' THEN '{}'::jsonb ELSE admin_permissions END
   WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 ELSE
   RAISE EXCEPTION 'Unsupported member action';
 END IF;
END;
$function$

REVOKE ALL ON FUNCTION public.manage_conversation_member(uuid,uuid,text,text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.manage_conversation_member(uuid,uuid,text,text) TO authenticated;
