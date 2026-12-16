-- AMZ Messenger v0.10 foundations: push registrations, managed app devices,
-- user-defined folders, story audience/replies, and invite approval workflow.
CREATE TABLE IF NOT EXISTS public.device_registrations (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 device_id text NOT NULL,
 device_name text NOT NULL DEFAULT 'Android device',
 platform text NOT NULL DEFAULT 'android' CHECK (platform IN ('android')),
 push_token text,
 app_version text,
 last_active_at timestamptz NOT NULL DEFAULT now(),
 revoked_at timestamptz,
 created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(user_id,device_id)
);
CREATE INDEX IF NOT EXISTS device_registrations_user_active_idx
 ON public.device_registrations(user_id,last_active_at DESC) WHERE revoked_at IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS device_registrations_push_token_idx
 ON public.device_registrations(push_token) WHERE push_token IS NOT NULL;

ALTER TABLE public.device_registrations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Users read own devices" ON public.device_registrations;
CREATE POLICY "Users read own devices" ON public.device_registrations
 FOR SELECT TO authenticated USING(user_id=(SELECT auth.uid()));
REVOKE ALL ON public.device_registrations FROM anon,authenticated;
GRANT SELECT ON public.device_registrations TO authenticated;

CREATE OR REPLACE FUNCTION public.register_device(p_device_id text,p_device_name text,p_push_token text DEFAULT NULL,p_app_version text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_id uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF p_device_id IS NULL OR length(p_device_id) NOT BETWEEN 8 AND 128 THEN RAISE EXCEPTION 'Invalid device id'; END IF;
 INSERT INTO public.device_registrations(user_id,device_id,device_name,push_token,app_version,last_active_at,revoked_at)
 VALUES(v_uid,p_device_id,left(coalesce(p_device_name,'Android device'),100),p_push_token,p_app_version,now(),NULL)
 ON CONFLICT(user_id,device_id) DO UPDATE SET device_name=excluded.device_name,push_token=excluded.push_token,app_version=excluded.app_version,last_active_at=now(),revoked_at=NULL
 RETURNING id INTO v_id;
 RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION public.list_my_devices()
RETURNS SETOF public.device_registrations LANGUAGE sql SECURITY DEFINER SET search_path=''
AS $$ SELECT * FROM public.device_registrations WHERE user_id=(SELECT auth.uid()) ORDER BY last_active_at DESC $$;

CREATE OR REPLACE FUNCTION public.revoke_my_device(p_device_id text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 UPDATE public.device_registrations SET revoked_at=now(),push_token=NULL
 WHERE user_id=(SELECT auth.uid()) AND device_id=p_device_id AND device_id<>coalesce(current_setting('request.headers',true)::json->>'x-amz-device-id','');
 RETURN FOUND;
END $$;

CREATE OR REPLACE FUNCTION public.check_current_device(p_device_id text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_revoked timestamptz;
BEGIN
 SELECT revoked_at INTO v_revoked FROM public.device_registrations WHERE user_id=v_uid AND device_id=p_device_id;
 RETURN v_uid IS NOT NULL AND FOUND AND v_revoked IS NULL;
END $$;

CREATE TABLE IF NOT EXISTS public.push_notification_preferences(
 user_id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
 messages_enabled boolean NOT NULL DEFAULT true,
 groups_enabled boolean NOT NULL DEFAULT true,
 channels_enabled boolean NOT NULL DEFAULT true,
 stories_enabled boolean NOT NULL DEFAULT false,
 preview_enabled boolean NOT NULL DEFAULT true,
 updated_at timestamptz NOT NULL DEFAULT now()
);
ALTER TABLE public.push_notification_preferences ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Users manage own notification preferences" ON public.push_notification_preferences;
CREATE POLICY "Users manage own notification preferences" ON public.push_notification_preferences
 FOR ALL TO authenticated USING(user_id=(SELECT auth.uid())) WITH CHECK(user_id=(SELECT auth.uid()));

CREATE TABLE IF NOT EXISTS public.user_chat_folders(
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 name text NOT NULL CHECK(char_length(btrim(name)) BETWEEN 1 AND 32),
 icon text NOT NULL DEFAULT 'folder',
 conversation_types text[] NOT NULL DEFAULT ARRAY['direct','group','channel'],
 include_muted boolean NOT NULL DEFAULT true,
 created_at timestamptz NOT NULL DEFAULT now(),
 sort_order integer NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS user_chat_folders_owner_idx ON public.user_chat_folders(user_id,sort_order);
ALTER TABLE public.user_chat_folders ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Users manage own folders" ON public.user_chat_folders;
CREATE POLICY "Users manage own folders" ON public.user_chat_folders
 FOR ALL TO authenticated USING(user_id=(SELECT auth.uid())) WITH CHECK(user_id=(SELECT auth.uid()));

ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS audience text NOT NULL DEFAULT 'everyone'
 CHECK(audience IN ('everyone','contacts','close_friends','selected'));
ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS allowed_user_ids uuid[] NOT NULL DEFAULT '{}'::uuid[];
ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS replies_enabled boolean NOT NULL DEFAULT true;
ALTER TABLE public.stories ADD COLUMN IF NOT EXISTS close_friends_only boolean NOT NULL DEFAULT false;

CREATE TABLE IF NOT EXISTS public.story_replies(
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 story_id uuid NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
 sender_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 body text NOT NULL CHECK(char_length(btrim(body)) BETWEEN 1 AND 1000),
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS story_replies_story_idx ON public.story_replies(story_id,created_at);
ALTER TABLE public.story_replies ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Story owner and sender read replies" ON public.story_replies;
CREATE POLICY "Story owner and sender read replies" ON public.story_replies FOR SELECT TO authenticated
 USING(sender_id=(SELECT auth.uid()) OR EXISTS(SELECT 1 FROM public.stories s WHERE s.id=story_id AND s.user_id=(SELECT auth.uid())));
DROP POLICY IF EXISTS "Allowed viewers reply to stories" ON public.story_replies;
CREATE POLICY "Allowed viewers reply to stories" ON public.story_replies FOR INSERT TO authenticated
 WITH CHECK(sender_id=(SELECT auth.uid()) AND EXISTS(
  SELECT 1 FROM public.stories s WHERE s.id=story_id AND s.replies_enabled=true
   AND s.expires_at>now()
   AND (s.audience='everyone' OR (s.audience='selected' AND (SELECT auth.uid())=ANY(s.allowed_user_ids))
    OR (s.audience='contacts' AND EXISTS(SELECT 1 FROM public.conversation_members a JOIN public.conversation_members b ON a.conversation_id=b.conversation_id WHERE a.user_id=s.user_id AND b.user_id=(SELECT auth.uid()) AND a.user_id<>b.user_id))
    OR (s.audience='close_friends' AND EXISTS(SELECT 1 FROM public.story_close_friends cf WHERE cf.owner_id=s.user_id AND cf.friend_id=(SELECT auth.uid()))))
 ));
CREATE TABLE IF NOT EXISTS public.story_close_friends(
 owner_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 friend_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 created_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(owner_id,friend_id), CHECK(owner_id<>friend_id)
);
ALTER TABLE public.story_close_friends ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Owners manage close friends" ON public.story_close_friends;
CREATE POLICY "Owners manage close friends" ON public.story_close_friends FOR ALL TO authenticated
 USING(owner_id=(SELECT auth.uid())) WITH CHECK(owner_id=(SELECT auth.uid()));

CREATE OR REPLACE FUNCTION public.request_conversation_join(p_invite_code text)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_conv uuid; v_required boolean; v_req uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT id,requires_invite_approval INTO v_conv,v_required FROM public.conversations
 WHERE invite_code=p_invite_code AND (invite_expires_at IS NULL OR invite_expires_at>now())
 AND (invite_max_uses IS NULL OR invite_uses<invite_max_uses);
 IF v_conv IS NULL THEN RAISE EXCEPTION 'Invite is invalid or expired'; END IF;
 IF NOT v_required THEN
  PERFORM public.join_conversation_by_invite(p_invite_code);
  RETURN NULL;
 END IF;
 INSERT INTO public.conversation_join_requests(conversation_id,user_id,invite_code)
 VALUES(v_conv,v_uid,p_invite_code)
 ON CONFLICT(conversation_id,user_id) DO UPDATE SET status='pending',created_at=now(),reviewed_at=NULL,reviewed_by=NULL
 RETURNING id INTO v_req;
 RETURN v_req;
END $$;

CREATE OR REPLACE FUNCTION public.review_conversation_join_request(p_request_id uuid,p_approve boolean)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_req public.conversation_join_requests%ROWTYPE; v_role text;
BEGIN
 SELECT * INTO v_req FROM public.conversation_join_requests WHERE id=p_request_id FOR UPDATE;
 IF NOT FOUND THEN RETURN false; END IF;
 SELECT role INTO v_role FROM public.conversation_members WHERE conversation_id=v_req.conversation_id AND user_id=v_uid;
 IF v_role IS NULL OR v_role NOT IN ('owner','admin') THEN RAISE EXCEPTION 'Administrator permission required'; END IF;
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

CREATE OR REPLACE FUNCTION public.get_pending_join_requests(p_conversation_id uuid)
RETURNS TABLE(id uuid,user_id uuid,created_at timestamptz)
LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=(SELECT auth.uid()) AND role IN ('owner','admin')) THEN
  RAISE EXCEPTION 'Administrator permission required';
 END IF;
 RETURN QUERY SELECT r.id,r.user_id,r.created_at FROM public.conversation_join_requests r
 WHERE r.conversation_id=p_conversation_id AND r.status='pending' ORDER BY r.created_at;
END $$;

GRANT EXECUTE ON FUNCTION public.register_device(text,text,text,text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.list_my_devices() TO authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_my_device(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.check_current_device(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.request_conversation_join(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.review_conversation_join_request(uuid,boolean) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_pending_join_requests(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.register_device(text,text,text,text) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.list_my_devices() FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.revoke_my_device(text) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.check_current_device(text) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.request_conversation_join(text) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.review_conversation_join_request(uuid,boolean) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.get_pending_join_requests(uuid) FROM PUBLIC,anon;
