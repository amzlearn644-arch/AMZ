CREATE OR REPLACE FUNCTION private.has_conversation_permission(p_conversation_id uuid,p_permission text)
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=''
AS $$
 SELECT EXISTS(
  SELECT 1 FROM public.conversation_members cm
  WHERE cm.conversation_id=p_conversation_id AND cm.user_id=(SELECT auth.uid())
   AND (cm.role='owner' OR (cm.role='admin' AND coalesce(cm.admin_permissions->>p_permission,'false')='true'))
 )
$$;
REVOKE ALL ON FUNCTION private.has_conversation_permission(uuid,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION private.has_conversation_permission(uuid,text) TO authenticated;

CREATE OR REPLACE FUNCTION public.create_conversation_topic(p_conversation_id uuid,p_name text,p_description text DEFAULT '',p_icon_emoji text DEFAULT '💬')
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_id uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_topics') THEN RAISE EXCEPTION 'Topic management permission required'; END IF;
 IF char_length(btrim(p_name)) NOT BETWEEN 1 AND 80 OR char_length(coalesce(p_description,''))>300 THEN RAISE EXCEPTION 'Invalid topic details'; END IF;
 INSERT INTO public.conversation_topics(conversation_id,name,description,icon_emoji,created_by)
 VALUES(p_conversation_id,btrim(p_name),coalesce(p_description,''),coalesce(p_icon_emoji,'💬'),v_uid) RETURNING id INTO v_id;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,action,details)
 VALUES(p_conversation_id,v_uid,'topic_created',jsonb_build_object('topic_id',v_id,'name',btrim(p_name)));
 RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION public.set_topic_closed(p_topic_id uuid,p_closed boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_conversation uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT conversation_id INTO v_conversation FROM public.conversation_topics WHERE id=p_topic_id;
 IF v_conversation IS NULL OR NOT private.has_conversation_permission(v_conversation,'manage_topics') THEN RAISE EXCEPTION 'Topic management permission required'; END IF;
 UPDATE public.conversation_topics SET is_closed=coalesce(p_closed,false) WHERE id=p_topic_id;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,action,details)
 VALUES(v_conversation,v_uid,'topic_closed',jsonb_build_object('topic_id',p_topic_id,'closed',p_closed));
END $$;

CREATE OR REPLACE FUNCTION public.create_conversation_invite(p_conversation_id uuid,p_expires_in_hours integer DEFAULT 168,p_max_uses integer DEFAULT NULL)
RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); generated_code text;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_invites') THEN RAISE EXCEPTION 'Invite management permission required'; END IF;
 IF p_expires_in_hours NOT BETWEEN 1 AND 8760 THEN RAISE EXCEPTION 'Invalid invite expiry'; END IF;
 IF p_max_uses IS NOT NULL AND p_max_uses NOT BETWEEN 1 AND 10000 THEN RAISE EXCEPTION 'Invalid invite use limit'; END IF;
 generated_code:=replace(gen_random_uuid()::text,'-','');
 UPDATE public.conversations SET invite_code=generated_code,invite_expires_at=now()+make_interval(hours=>p_expires_in_hours),
  invite_max_uses=p_max_uses,invite_uses=0 WHERE id=p_conversation_id AND conversation_type IN ('group','channel');
 IF NOT FOUND THEN RAISE EXCEPTION 'Conversation not found'; END IF;
 RETURN generated_code;
END $$;

CREATE OR REPLACE FUNCTION public.manage_conversation_member(p_conversation_id uuid,p_user_id uuid,p_action text,p_role text DEFAULT 'member')
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_role text; v_owner uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT role INTO v_role FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
 SELECT created_by INTO v_owner FROM public.conversations WHERE id=p_conversation_id;
 IF v_role IS NULL THEN RAISE EXCEPTION 'Not a conversation member'; END IF;
 IF p_action='leave' AND p_user_id=v_uid THEN
  IF v_role='owner' THEN RAISE EXCEPTION 'Transfer ownership before leaving'; END IF;
  DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
  RETURN;
 END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_members') THEN RAISE EXCEPTION 'Member management permission required'; END IF;
 IF p_user_id=v_owner THEN RAISE EXCEPTION 'The owner cannot be removed or demoted'; END IF;
 IF p_action='remove' THEN
  DELETE FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 ELSIF p_action='promote' THEN
  IF v_role<>'owner' OR p_role NOT IN ('admin','member') THEN RAISE EXCEPTION 'Only the owner can change admin roles'; END IF;
  UPDATE public.conversation_members SET role=p_role,admin_permissions=CASE WHEN p_role='member' THEN '{}'::jsonb ELSE admin_permissions END
  WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 ELSE RAISE EXCEPTION 'Unsupported member action'; END IF;
END $$;

CREATE OR REPLACE FUNCTION public.update_conversation_metadata(p_conversation_id uuid,p_title text,p_description text,p_slow_mode_seconds integer)
RETURNS void LANGUAGE plpgsql SET search_path=''
AS $$
DECLARE v_type text;
BEGIN
 IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF NOT private.has_conversation_permission(p_conversation_id,'manage_info') THEN RAISE EXCEPTION 'Conversation info permission required'; END IF;
 SELECT conversation_type INTO v_type FROM public.conversations WHERE id=p_conversation_id;
 IF v_type NOT IN ('group','channel') THEN RAISE EXCEPTION 'Only groups and channels can be edited'; END IF;
 IF p_title IS NULL OR length(btrim(p_title)) NOT BETWEEN 2 AND 60 OR length(coalesce(p_description,''))>500 OR p_slow_mode_seconds NOT BETWEEN 0 AND 3600 THEN RAISE EXCEPTION 'Invalid conversation settings'; END IF;
 UPDATE public.conversations SET title=btrim(p_title),description=btrim(coalesce(p_description,'')),slow_mode_seconds=p_slow_mode_seconds,updated_at=now()
 WHERE id=p_conversation_id;
END $$;
