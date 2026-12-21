-- Rozhinagram group/channel permissions, public previews, profile search privacy and hard deletion.
-- Captured from the verified live schema after successful deployment.

ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS is_searchable boolean NOT NULL DEFAULT true;

-- Column-level profile access deliberately excludes phone_number.
GRANT SELECT (
  id, username, display_name, avatar_url, bio, last_seen_at,
  last_seen_visibility, profile_photo_visibility, typing_visibility,
  read_receipts_enabled, public_key, is_searchable
) ON public.profiles TO authenticated;
GRANT UPDATE (
  display_name, bio, avatar_url, last_seen_at, last_seen_visibility,
  profile_photo_visibility, typing_visibility, read_receipts_enabled, is_searchable
) ON public.profiles TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_profile_view(uuid) TO authenticated;

DROP POLICY IF EXISTS "Authenticated users can discover public groups" ON public.conversations;
CREATE POLICY "Authenticated users can discover public groups"
ON public.conversations FOR SELECT TO authenticated
USING (conversation_type='group' AND is_public IS TRUE);

DROP POLICY IF EXISTS "Members can view messages" ON public.messages;
DROP POLICY IF EXISTS "Members and public previews can view messages" ON public.messages;
CREATE POLICY "Members and public previews can view messages"
ON public.messages FOR SELECT TO authenticated
USING (
  (expires_at IS NULL OR expires_at > statement_timestamp())
  AND (
    private.is_conversation_member(conversation_id)
    OR EXISTS (
      SELECT 1 FROM public.conversations c
      WHERE c.id=messages.conversation_id
        AND c.conversation_type IN ('group','channel')
        AND c.is_public IS TRUE
    )
  )
);

DROP POLICY IF EXISTS "Members can send messages as themselves" ON public.messages;
CREATE POLICY "Members can send messages as themselves"
ON public.messages FOR INSERT TO authenticated
WITH CHECK (
  sender_id=(SELECT auth.uid())
  AND EXISTS (
    SELECT 1
    FROM public.conversation_members cm
    JOIN public.conversations c ON c.id=cm.conversation_id
    WHERE cm.conversation_id=messages.conversation_id
      AND cm.user_id=(SELECT auth.uid())
      AND (
        c.conversation_type IN ('direct','group')
        OR (
          c.conversation_type='channel'
          AND c.created_by=(SELECT auth.uid())
          AND cm.role='owner'
        )
      )
  )
);

DROP POLICY IF EXISTS "Conversation admins update group metadata" ON public.conversations;
DROP POLICY IF EXISTS "Conversation managers update permitted metadata" ON public.conversations;
CREATE POLICY "Conversation managers update permitted metadata"
ON public.conversations FOR UPDATE TO authenticated
USING (
  (conversation_type='group' AND private.has_conversation_permission(id,'manage_info'))
  OR (conversation_type='channel' AND created_by=(SELECT auth.uid()))
)
WITH CHECK (
  (conversation_type='group' AND private.has_conversation_permission(id,'manage_info'))
  OR (conversation_type='channel' AND created_by=(SELECT auth.uid()))
);

-- Historical channel admin roles are normalized to subscribers. Channels have one owner/publisher.
UPDATE public.conversation_members cm
SET role='member',admin_permissions='{}'::jsonb
FROM public.conversations c
WHERE c.id=cm.conversation_id AND c.conversation_type='channel' AND cm.role='admin';

CREATE OR REPLACE FUNCTION public.clear_direct_history_for_everyone(p_conversation_id uuid)
 RETURNS integer
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_count integer;
BEGIN
  IF v_uid IS NULL OR NOT private.is_conversation_member(p_conversation_id)
     OR NOT EXISTS (
       SELECT 1 FROM public.conversations c
       WHERE c.id=p_conversation_id AND c.conversation_type='direct'
     ) THEN
    RAISE EXCEPTION 'Only members of a private chat can clear it for everyone';
  END IF;

  BEGIN
    DELETE FROM storage.objects o
    USING public.messages m
    WHERE m.conversation_id=p_conversation_id
      AND m.attachment_path IS NOT NULL
      AND o.bucket_id='amz-chat-files'
      AND o.name=m.attachment_path;
  EXCEPTION WHEN OTHERS THEN
    RAISE WARNING 'Attachment cleanup failed while clearing direct history: %', SQLERRM;
  END;

  DELETE FROM public.messages WHERE conversation_id=p_conversation_id;
  GET DIAGNOSTICS v_count = ROW_COUNT;
  RETURN v_count;
END;
$function$


CREATE OR REPLACE FUNCTION public.create_conversation_topic(p_conversation_id uuid, p_name text, p_description text DEFAULT ''::text, p_icon_emoji text DEFAULT '💬'::text)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_id uuid;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF NOT EXISTS (SELECT 1 FROM public.conversations WHERE id=p_conversation_id AND conversation_type='group') THEN
    RAISE EXCEPTION 'Topics are only available in groups';
  END IF;
  IF NOT private.has_conversation_permission(p_conversation_id,'manage_topics') THEN
    RAISE EXCEPTION 'Topic management permission required';
  END IF;
  IF char_length(btrim(p_name)) NOT BETWEEN 1 AND 80 OR char_length(coalesce(p_description,''))>300 THEN
    RAISE EXCEPTION 'Invalid topic details';
  END IF;
  INSERT INTO public.conversation_topics(conversation_id,name,description,icon_emoji,created_by)
  VALUES(p_conversation_id,btrim(p_name),coalesce(p_description,''),coalesce(p_icon_emoji,'💬'))
  RETURNING id INTO v_id;
  INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,action,details)
  VALUES(p_conversation_id,v_uid,'topic_created',jsonb_build_object('topic_id',v_id,'name',btrim(p_name)));
  RETURN v_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.create_group_with_visibility(p_title text, p_member_ids uuid[] DEFAULT ARRAY[]::uuid[], p_is_public boolean DEFAULT false)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_id uuid;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF p_title IS NULL OR char_length(btrim(p_title)) NOT BETWEEN 2 AND 80 THEN
    RAISE EXCEPTION 'Group title must be between 2 and 80 characters';
  END IF;
  IF coalesce(cardinality(p_member_ids), 0) > 99 THEN
    RAISE EXCEPTION 'Too many members';
  END IF;
  IF EXISTS (
    SELECT 1 FROM unnest(coalesce(p_member_ids, ARRAY[]::uuid[])) AS requested(user_id)
    WHERE requested.user_id = v_uid
       OR NOT EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = requested.user_id)
  ) THEN
    RAISE EXCEPTION 'One or more selected members are invalid';
  END IF;

  INSERT INTO public.conversations(title, is_group, created_by, conversation_type, is_public)
  VALUES (btrim(p_title), true, v_uid, 'group', coalesce(p_is_public, false))
  RETURNING id INTO v_id;

  INSERT INTO public.conversation_members(conversation_id, user_id, role)
  VALUES (v_id, v_uid, 'owner');

  INSERT INTO public.conversation_members(conversation_id, user_id, role)
  SELECT v_id, requested.user_id, 'member'
  FROM (
    SELECT DISTINCT unnest(coalesce(p_member_ids, ARRAY[]::uuid[])) AS user_id
  ) requested
  ON CONFLICT (conversation_id, user_id) DO NOTHING;

  RETURN v_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.delete_direct_chat_for_everyone(p_conversation_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_type text;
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

  BEGIN
    DELETE FROM storage.objects o
    USING public.messages m
    WHERE m.conversation_id=p_conversation_id
      AND m.attachment_path IS NOT NULL
      AND o.bucket_id='amz-chat-files'
      AND o.name=m.attachment_path;
  EXCEPTION WHEN OTHERS THEN
    RAISE WARNING 'Attachment cleanup failed while deleting direct chat: %', SQLERRM;
  END;

  DELETE FROM public.conversations WHERE id=p_conversation_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.delete_group_channel_for_everyone(p_conversation_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_type text;
  v_creator uuid;
  v_avatar_path text;
  v_role text;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

  SELECT c.conversation_type,c.created_by,c.avatar_path,cm.role
  INTO v_type,v_creator,v_avatar_path,v_role
  FROM public.conversations c
  LEFT JOIN public.conversation_members cm
    ON cm.conversation_id=c.id AND cm.user_id=v_uid
  WHERE c.id=p_conversation_id
  FOR UPDATE OF c;

  IF v_type NOT IN ('group','channel') OR v_role IS NULL THEN
    RAISE EXCEPTION 'Only members can delete a group or channel';
  END IF;

  IF v_type='channel' THEN
    IF v_role <> 'owner' OR v_creator <> v_uid THEN
      RAISE EXCEPTION 'Only the channel owner can delete the channel';
    END IF;
  ELSIF NOT private.has_conversation_permission(p_conversation_id,'delete_conversation') THEN
    RAISE EXCEPTION 'Group deletion permission required';
  END IF;

  BEGIN
    DELETE FROM storage.objects o
    USING public.messages m
    WHERE m.conversation_id=p_conversation_id
      AND m.attachment_path IS NOT NULL
      AND o.bucket_id='amz-chat-files'
      AND o.name=m.attachment_path;
    IF v_avatar_path IS NOT NULL THEN
      DELETE FROM storage.objects WHERE bucket_id='amz-conversation-avatars' AND name=v_avatar_path;
    END IF;
  EXCEPTION WHEN OTHERS THEN
    RAISE WARNING 'Storage cleanup failed while deleting conversation %: %',p_conversation_id,SQLERRM;
  END;

  DELETE FROM public.conversations WHERE id=p_conversation_id;
  RETURN TRUE;
END;
$function$


CREATE OR REPLACE FUNCTION public.delete_message_for_everyone(p_message_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_conversation uuid;
  v_sender uuid;
  v_type text;
  v_role text;
  v_attachment text;
  v_changed integer;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

  SELECT m.conversation_id,m.sender_id,c.conversation_type,cm.role,m.attachment_path
  INTO v_conversation,v_sender,v_type,v_role,v_attachment
  FROM public.messages m
  JOIN public.conversations c ON c.id=m.conversation_id
  JOIN public.conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=v_uid
  WHERE m.id=p_message_id
  FOR UPDATE OF m;

  IF v_conversation IS NULL THEN RETURN false; END IF;

  IF v_sender <> v_uid THEN
    IF v_type='group' AND private.has_conversation_permission(v_conversation,'manage_messages') THEN
      NULL;
    ELSIF v_type='channel' AND v_role='owner'
      AND EXISTS (SELECT 1 FROM public.conversations c WHERE c.id=v_conversation AND c.created_by=v_uid) THEN
      NULL;
    ELSE
      RETURN false;
    END IF;
  END IF;

  IF v_attachment IS NOT NULL THEN
    BEGIN
      DELETE FROM storage.objects
      WHERE bucket_id='amz-chat-files' AND name=v_attachment;
    EXCEPTION WHEN OTHERS THEN
      RAISE WARNING 'Attachment cleanup failed for message %: %', p_message_id, SQLERRM;
    END;
  END IF;

  DELETE FROM public.messages WHERE id=p_message_id;
  GET DIAGNOSTICS v_changed = ROW_COUNT;
  RETURN v_changed = 1;
END;
$function$


CREATE OR REPLACE FUNCTION public.get_pending_join_requests(p_conversation_id uuid)
 RETURNS TABLE(id uuid, user_id uuid, created_at timestamp with time zone)
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
BEGIN
  IF (SELECT auth.uid()) IS NULL
     OR NOT EXISTS (SELECT 1 FROM public.conversations WHERE id=p_conversation_id AND conversation_type='group')
     OR NOT private.has_conversation_permission(p_conversation_id,'manage_members') THEN
    RAISE EXCEPTION 'Group member management permission required';
  END IF;
  RETURN QUERY
  SELECT r.id,r.user_id,r.created_at
  FROM public.conversation_join_requests r
  WHERE r.conversation_id=p_conversation_id AND r.status='pending'
  ORDER BY r.created_at;
END;
$function$


CREATE OR REPLACE FUNCTION public.get_profile_searchability(p_user_id uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  SELECT CASE
    WHEN p_user_id = (SELECT auth.uid()) THEN coalesce(p.is_searchable, true)
    ELSE true
  END
  FROM public.profiles p
  WHERE p.id = p_user_id;
$function$


CREATE OR REPLACE FUNCTION public.join_public_group(p_conversation_id uuid)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_approval boolean;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;

  SELECT c.requires_invite_approval INTO v_approval
  FROM public.conversations c
  WHERE c.id = p_conversation_id
    AND c.conversation_type = 'group'
    AND c.is_public IS TRUE
  FOR UPDATE;

  IF NOT FOUND THEN RAISE EXCEPTION 'This group is not public or no longer exists'; END IF;

  IF coalesce(v_approval, false) THEN
    INSERT INTO public.conversation_join_requests(conversation_id, user_id, invite_code)
    VALUES (p_conversation_id, v_uid, NULL)
    ON CONFLICT (conversation_id, user_id)
    DO UPDATE SET status = 'pending', created_at = now(), reviewed_at = NULL, reviewed_by = NULL;
    RETURN false;
  END IF;

  INSERT INTO public.conversation_members(conversation_id, user_id, role, is_archived, joined_via_invite)
  VALUES (p_conversation_id, v_uid, 'member', false, false)
  ON CONFLICT (conversation_id, user_id) DO UPDATE SET is_archived = false;

  RETURN true;
END;
$function$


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


CREATE OR REPLACE FUNCTION public.review_conversation_join_request(p_request_id uuid, p_approve boolean)
 RETURNS boolean
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_req public.conversation_join_requests%ROWTYPE;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  SELECT * INTO v_req FROM public.conversation_join_requests WHERE id=p_request_id FOR UPDATE;
  IF NOT FOUND THEN RETURN false; END IF;
  IF NOT EXISTS (SELECT 1 FROM public.conversations WHERE id=v_req.conversation_id AND conversation_type='group')
     OR NOT private.has_conversation_permission(v_req.conversation_id,'manage_members') THEN
    RAISE EXCEPTION 'Group member management permission required';
  END IF;
  IF v_req.status <> 'pending' THEN RETURN false; END IF;

  UPDATE public.conversation_join_requests
  SET status=CASE WHEN p_approve THEN 'approved' ELSE 'rejected' END,
      reviewed_at=now(),reviewed_by=v_uid
  WHERE id=p_request_id;

  IF p_approve THEN
    INSERT INTO public.conversation_members(conversation_id,user_id,role,joined_via_invite)
    VALUES(v_req.conversation_id,v_req.user_id,'member',true)
    ON CONFLICT(conversation_id,user_id) DO NOTHING;
    UPDATE public.conversations SET invite_uses=invite_uses+1 WHERE id=v_req.conversation_id;
  END IF;

  INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,target_user_id,action,details)
  VALUES(v_req.conversation_id,v_uid,v_req.user_id,
         CASE WHEN p_approve THEN 'invite_approved' ELSE 'invite_rejected' END,
         jsonb_build_object('request_id',p_request_id));
  RETURN true;
END;
$function$


CREATE OR REPLACE FUNCTION public.schedule_message(p_id uuid, p_conversation_id uuid, p_body text, p_send_at timestamp with time zone, p_reply_to uuid DEFAULT NULL::uuid, p_expires_in_seconds bigint DEFAULT NULL::bigint)
 RETURNS uuid
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_user uuid := (SELECT auth.uid());
  v_type text;
  v_creator uuid;
  v_role text;
BEGIN
  IF v_user IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF p_send_at <= now() OR p_send_at > now() + interval '30 days' THEN
    RAISE EXCEPTION 'Scheduled time must be within the next 30 days';
  END IF;
  IF char_length(btrim(p_body)) NOT BETWEEN 1 AND 10000 THEN RAISE EXCEPTION 'Invalid message body'; END IF;
  IF p_expires_in_seconds IS NOT NULL AND p_expires_in_seconds NOT BETWEEN 1 AND 2592000 THEN
    RAISE EXCEPTION 'Invalid expiration duration';
  END IF;

  SELECT c.conversation_type,c.created_by,cm.role INTO v_type,v_creator,v_role
  FROM public.conversations c
  JOIN public.conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=v_user
  WHERE c.id=p_conversation_id;
  IF v_type IS NULL THEN RAISE EXCEPTION 'Not a conversation member'; END IF;
  IF v_type='channel' AND (v_role<>'owner' OR v_creator<>v_user) THEN
    RAISE EXCEPTION 'Only the channel owner can schedule channel posts';
  END IF;

  INSERT INTO public.scheduled_messages(id,conversation_id,sender_id,body,reply_to,expires_in_seconds,send_at)
  VALUES(p_id,p_conversation_id,v_user,btrim(p_body),p_reply_to,p_expires_in_seconds,p_send_at)
  ON CONFLICT(id) DO NOTHING;
  RETURN p_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.search_profiles_normalized(p_query text, p_limit integer DEFAULT 30)
 RETURNS TABLE(id uuid, username text, display_name text, avatar_url text, bio text, last_seen_visibility text, profile_photo_visibility text, typing_visibility text, read_receipts_enabled boolean, public_key text)
 LANGUAGE sql
 STABLE
 SET search_path TO ''
AS $function$
  WITH q AS (
    SELECT translate(
      replace(replace(lower(regexp_replace(btrim(coalesce(p_query, '')), '^@', '')), chr(8204), ''), chr(8205), ''),
      'يك',
      'یک'
    ) AS term
  )
  SELECT p.id, p.username, p.display_name, p.avatar_url, p.bio,
         p.last_seen_visibility, p.profile_photo_visibility,
         p.typing_visibility, p.read_receipts_enabled, p.public_key
  FROM public.profiles p
  CROSS JOIN q
  WHERE q.term <> ''
    AND p.is_searchable IS TRUE
    AND (
      translate(replace(replace(lower(coalesce(p.username, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
      OR translate(replace(replace(lower(coalesce(p.display_name, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
    )
  ORDER BY
    (translate(replace(replace(lower(coalesce(p.username, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE q.term || '%') DESC,
    p.display_name ASC
  LIMIT greatest(1, least(coalesce(p_limit, 30), 50));
$function$


CREATE OR REPLACE FUNCTION public.search_public_channels_for_preview(p_query text, p_limit integer DEFAULT 30)
 RETURNS TABLE(id uuid, title text, is_group boolean, created_by uuid, created_at timestamp with time zone, updated_at timestamp with time zone, conversation_type text, description text, is_public boolean, slow_mode_seconds integer, is_verified boolean, requires_invite_approval boolean, avatar_path text)
 LANGUAGE sql
 STABLE
 SET search_path TO ''
AS $function$
  WITH q AS (SELECT translate(replace(replace(lower(btrim(coalesce(p_query,''))), chr(8204), ''), chr(8205), ''),'يك','یک') term)
  SELECT c.id,c.title,c.is_group,c.created_by,c.created_at,c.updated_at,c.conversation_type,
         c.description,c.is_public,c.slow_mode_seconds,c.is_verified,c.requires_invite_approval,c.avatar_path
  FROM public.conversations c CROSS JOIN q
  WHERE c.conversation_type='channel' AND c.is_public IS TRUE AND q.term <> ''
    AND (
      translate(replace(replace(lower(coalesce(c.title,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE '%'||q.term||'%'
      OR translate(replace(replace(lower(coalesce(c.description,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE '%'||q.term||'%'
    )
  ORDER BY (translate(replace(replace(lower(coalesce(c.title,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE q.term||'%') DESC,
           c.updated_at DESC
  LIMIT greatest(1,least(coalesce(p_limit,30),50));
$function$


CREATE OR REPLACE FUNCTION public.search_public_groups_for_preview(p_query text, p_limit integer DEFAULT 30)
 RETURNS TABLE(id uuid, title text, is_group boolean, created_by uuid, created_at timestamp with time zone, updated_at timestamp with time zone, conversation_type text, description text, is_public boolean, slow_mode_seconds integer, is_verified boolean, requires_invite_approval boolean, avatar_path text)
 LANGUAGE sql
 STABLE
 SET search_path TO ''
AS $function$
  WITH q AS (SELECT translate(replace(replace(lower(btrim(coalesce(p_query,''))), chr(8204), ''), chr(8205), ''),'يك','یک') term)
  SELECT c.id,c.title,c.is_group,c.created_by,c.created_at,c.updated_at,c.conversation_type,
         c.description,c.is_public,c.slow_mode_seconds,c.is_verified,c.requires_invite_approval,c.avatar_path
  FROM public.conversations c CROSS JOIN q
  WHERE c.conversation_type='group' AND c.is_public IS TRUE AND q.term <> ''
    AND (
      translate(replace(replace(lower(coalesce(c.title,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE '%'||q.term||'%'
      OR translate(replace(replace(lower(coalesce(c.description,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE '%'||q.term||'%'
    )
  ORDER BY (translate(replace(replace(lower(coalesce(c.title,'')),chr(8204),''),chr(8205),''),'يك','یک') LIKE q.term||'%') DESC,
           c.updated_at DESC
  LIMIT greatest(1,least(coalesce(p_limit,30),50));
$function$


CREATE OR REPLACE FUNCTION public.set_conversation_admin_role(p_conversation_id uuid, p_user_id uuid, p_role text, p_permissions jsonb DEFAULT '{}'::jsonb)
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
  v_permissions jsonb := coalesce(p_permissions, '{}'::jsonb);
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  SELECT conversation_type INTO v_type FROM public.conversations WHERE id = p_conversation_id;
  IF v_type IS DISTINCT FROM 'group' THEN RAISE EXCEPTION 'Only groups can have administrators'; END IF;
  IF p_role NOT IN ('admin','member') THEN RAISE EXCEPTION 'Invalid role'; END IF;
  SELECT role INTO v_actor_role FROM public.conversation_members
    WHERE conversation_id = p_conversation_id AND user_id = v_uid;
  SELECT role INTO v_target_role FROM public.conversation_members
    WHERE conversation_id = p_conversation_id AND user_id = p_user_id;
  IF v_actor_role IS DISTINCT FROM 'owner' OR v_target_role IS NULL OR v_target_role = 'owner' THEN
    RAISE EXCEPTION 'Only the group owner can manage administrators';
  END IF;
  IF jsonb_typeof(v_permissions) <> 'object' THEN RAISE EXCEPTION 'Permissions must be an object'; END IF;
  IF EXISTS (
    SELECT 1 FROM jsonb_object_keys(v_permissions) AS k(key)
    WHERE k.key NOT IN ('manage_members','manage_topics','manage_invites','manage_info','manage_messages','delete_conversation')
  ) THEN RAISE EXCEPTION 'Unknown administrator permission'; END IF;
  IF EXISTS (
    SELECT 1 FROM jsonb_each(v_permissions) AS p(key,value)
    WHERE jsonb_typeof(p.value) <> 'boolean'
  ) THEN RAISE EXCEPTION 'Administrator permission values must be boolean'; END IF;

  UPDATE public.conversation_members
  SET role = p_role,
      admin_permissions = CASE WHEN p_role = 'admin' THEN v_permissions ELSE '{}'::jsonb END
  WHERE conversation_id = p_conversation_id AND user_id = p_user_id;

  INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,target_user_id,action,details)
  VALUES (p_conversation_id,v_uid,p_user_id,'role_changed',
          jsonb_build_object('role',p_role,'permissions',v_permissions));
END;
$function$


CREATE OR REPLACE FUNCTION public.set_conversation_invite_approval(p_conversation_id uuid, p_enabled boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
BEGIN
  IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF NOT EXISTS (SELECT 1 FROM public.conversations WHERE id=p_conversation_id AND conversation_type='group') THEN
    RAISE EXCEPTION 'Invite approval settings are only available in groups';
  END IF;
  IF NOT private.has_conversation_permission(p_conversation_id,'manage_invites') THEN
    RAISE EXCEPTION 'Invite management permission required';
  END IF;
  UPDATE public.conversations
  SET requires_invite_approval=coalesce(p_enabled,false),updated_at=now()
  WHERE id=p_conversation_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.set_group_visibility(p_conversation_id uuid, p_is_public boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
BEGIN
  IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  IF NOT EXISTS (
    SELECT 1 FROM public.conversations c
    WHERE c.id = p_conversation_id AND c.conversation_type = 'group'
  ) THEN
    RAISE EXCEPTION 'Only groups can change public/private visibility';
  END IF;
  IF NOT private.has_conversation_permission(p_conversation_id, 'manage_info') THEN
    RAISE EXCEPTION 'Group information permission required';
  END IF;
  UPDATE public.conversations
  SET is_public = coalesce(p_is_public, false), updated_at = now()
  WHERE id = p_conversation_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.toggle_message_pin(p_message_id uuid, p_pinned boolean)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_conversation uuid;
  v_type text;
  v_role text;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  SELECT m.conversation_id,c.conversation_type,cm.role
  INTO v_conversation,v_type,v_role
  FROM public.messages m
  JOIN public.conversations c ON c.id=m.conversation_id
  JOIN public.conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=v_uid
  WHERE m.id=p_message_id;
  IF v_conversation IS NULL THEN RAISE EXCEPTION 'Message not found'; END IF;

  IF v_type='group' AND NOT private.has_conversation_permission(v_conversation,'manage_messages') THEN
    RAISE EXCEPTION 'Message management permission required';
  ELSIF v_type='channel' AND (v_role <> 'owner' OR NOT EXISTS (
    SELECT 1 FROM public.conversations c WHERE c.id=v_conversation AND c.created_by=v_uid
  )) THEN
    RAISE EXCEPTION 'Only the channel owner can manage channel posts';
  END IF;

  UPDATE public.messages SET is_pinned=coalesce(p_pinned,false) WHERE id=p_message_id;
END;
$function$


CREATE OR REPLACE FUNCTION public.transfer_conversation_ownership(p_conversation_id uuid, p_new_owner_id uuid)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_type text;
  v_role text;
BEGIN
  IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
  SELECT c.conversation_type, cm.role INTO v_type, v_role
  FROM public.conversations c
  JOIN public.conversation_members cm ON cm.conversation_id=c.id AND cm.user_id=v_uid
  WHERE c.id=p_conversation_id;
  IF v_type IS DISTINCT FROM 'group' OR v_role IS DISTINCT FROM 'owner' THEN
    RAISE EXCEPTION 'Only a group owner can transfer ownership';
  END IF;
  IF p_new_owner_id = v_uid OR NOT EXISTS (
    SELECT 1 FROM public.conversation_members
    WHERE conversation_id=p_conversation_id AND user_id=p_new_owner_id AND role <> 'owner'
  ) THEN
    RAISE EXCEPTION 'New owner must be another group member';
  END IF;

  UPDATE public.conversation_members
  SET role='admin',
      admin_permissions=jsonb_build_object(
        'manage_members',true,'manage_topics',true,'manage_invites',true,
        'manage_info',true,'manage_messages',true,'delete_conversation',true
      )
  WHERE conversation_id=p_conversation_id AND user_id=v_uid;

  UPDATE public.conversation_members
  SET role='owner',admin_permissions='{}'::jsonb
  WHERE conversation_id=p_conversation_id AND user_id=p_new_owner_id;

  UPDATE public.conversations SET created_by=p_new_owner_id,updated_at=now()
  WHERE id=p_conversation_id AND conversation_type='group';
END;
$function$



-- Keep every RPC private to signed-in clients.
REVOKE ALL ON FUNCTION public.get_profile_searchability(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.search_profiles_normalized(text,integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.create_group_with_visibility(text,uuid[],boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.join_public_group(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.set_group_visibility(uuid,boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.search_public_channels_for_preview(text,integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.search_public_groups_for_preview(text,integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.set_conversation_admin_role(uuid,uuid,text,jsonb) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.manage_conversation_member(uuid,uuid,text,text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.transfer_conversation_ownership(uuid,uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.toggle_message_pin(uuid,boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.delete_message_for_everyone(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.clear_direct_history_for_everyone(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.delete_direct_chat_for_everyone(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.delete_group_channel_for_everyone(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.set_conversation_invite_approval(uuid,boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_pending_join_requests(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.review_conversation_join_request(uuid,boolean) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.schedule_message(uuid,uuid,text,timestamptz,uuid,bigint) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.create_conversation_topic(uuid,text,text,text) FROM PUBLIC, anon;

-- Execution rights for the application role.
GRANT EXECUTE ON FUNCTION public.get_profile_searchability(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.search_profiles_normalized(text,integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.create_group_with_visibility(text,uuid[],boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.join_public_group(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_group_visibility(uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.search_public_channels_for_preview(text,integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.search_public_groups_for_preview(text,integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_conversation_admin_role(uuid,uuid,text,jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.manage_conversation_member(uuid,uuid,text,text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.transfer_conversation_ownership(uuid,uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.toggle_message_pin(uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_message_for_everyone(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.clear_direct_history_for_everyone(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_direct_chat_for_everyone(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.delete_group_channel_for_everyone(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_conversation_invite_approval(uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_pending_join_requests(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.review_conversation_join_request(uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.schedule_message(uuid,uuid,text,timestamptz,uuid,bigint) TO authenticated;
GRANT EXECUTE ON FUNCTION public.create_conversation_topic(uuid,text,text,text) TO authenticated;
NOTIFY pgrst, 'reload schema';
