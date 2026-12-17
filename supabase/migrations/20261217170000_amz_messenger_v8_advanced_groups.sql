-- Advanced group foundations: forum topics, granular roles, moderation audit,
-- invite approval, multiple pinned messages, and poll quiz/anonymous modes.
CREATE TABLE IF NOT EXISTS public.conversation_topics (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  name text NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 80),
  description text NOT NULL DEFAULT '' CHECK (char_length(description) <= 300),
  icon_emoji text NOT NULL DEFAULT '💬',
  created_by uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  is_closed boolean NOT NULL DEFAULT false
);
CREATE INDEX IF NOT EXISTS conversation_topics_conversation_idx
 ON public.conversation_topics(conversation_id, created_at);

CREATE TABLE IF NOT EXISTS public.conversation_admin_audit (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
  actor_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  target_user_id uuid REFERENCES auth.users(id) ON DELETE SET NULL,
  action text NOT NULL CHECK (action IN ('role_changed','member_removed','topic_created','topic_closed','invite_approved','invite_rejected','message_pinned','message_unpinned')),
  details jsonb NOT NULL DEFAULT '{}'::jsonb,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS conversation_admin_audit_recent_idx
 ON public.conversation_admin_audit(conversation_id, created_at DESC);

ALTER TABLE public.conversation_members
 ADD COLUMN IF NOT EXISTS admin_permissions jsonb NOT NULL DEFAULT '{}'::jsonb;
ALTER TABLE public.conversations
 ADD COLUMN IF NOT EXISTS requires_invite_approval boolean NOT NULL DEFAULT false;
CREATE TABLE IF NOT EXISTS public.conversation_join_requests (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 invite_code text,
 status text NOT NULL DEFAULT 'pending' CHECK (status IN ('pending','approved','rejected')),
 created_at timestamptz NOT NULL DEFAULT now(),
 reviewed_at timestamptz,
 reviewed_by uuid REFERENCES auth.users(id) ON DELETE SET NULL,
 UNIQUE(conversation_id,user_id)
);
ALTER TABLE public.conversation_join_requests ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Users see own join requests" ON public.conversation_join_requests;
CREATE POLICY "Users see own join requests" ON public.conversation_join_requests
 FOR SELECT TO authenticated USING (user_id=(SELECT auth.uid()));
CREATE INDEX IF NOT EXISTS conversation_join_requests_pending_idx
 ON public.conversation_join_requests(conversation_id,created_at) WHERE status='pending';
REVOKE ALL ON public.conversation_join_requests FROM anon,authenticated;
GRANT SELECT ON public.conversation_join_requests TO authenticated;

ALTER TABLE public.conversation_topics ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_admin_audit ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Members can read conversation topics" ON public.conversation_topics;
CREATE POLICY "Members can read conversation topics" ON public.conversation_topics
 FOR SELECT TO authenticated USING (private.is_conversation_member(conversation_id));
DROP POLICY IF EXISTS "Members can read admin audit" ON public.conversation_admin_audit;
CREATE POLICY "Members can read admin audit" ON public.conversation_admin_audit
 FOR SELECT TO authenticated USING (private.is_conversation_member(conversation_id));

REVOKE ALL ON public.conversation_topics FROM anon, authenticated;
GRANT SELECT ON public.conversation_topics TO authenticated;
REVOKE ALL ON public.conversation_admin_audit FROM anon, authenticated;
GRANT SELECT ON public.conversation_admin_audit TO authenticated;

CREATE OR REPLACE FUNCTION public.create_conversation_topic(
 p_conversation_id uuid, p_name text, p_description text DEFAULT '', p_icon_emoji text DEFAULT '💬'
) RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid := auth.uid(); v_role text; v_id uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 SELECT role INTO v_role FROM public.conversation_members
 WHERE conversation_id=p_conversation_id AND user_id=v_uid;
 IF v_role NOT IN ('owner','admin') THEN RAISE EXCEPTION 'Administrator permission required'; END IF;
 IF char_length(btrim(p_name)) NOT BETWEEN 1 AND 80 OR char_length(coalesce(p_description,''))>300 THEN
  RAISE EXCEPTION 'Invalid topic details';
 END IF;
 INSERT INTO public.conversation_topics(conversation_id,name,description,icon_emoji,created_by)
 VALUES(p_conversation_id,btrim(p_name),coalesce(p_description,''),coalesce(p_icon_emoji,'💬'),v_uid)
 RETURNING id INTO v_id;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,action,details)
 VALUES(p_conversation_id,v_uid,'topic_created',jsonb_build_object('topic_id',v_id,'name',btrim(p_name)));
 RETURN v_id;
END $$;

CREATE OR REPLACE FUNCTION public.set_conversation_admin_role(
 p_conversation_id uuid, p_user_id uuid, p_role text, p_permissions jsonb DEFAULT '{}'::jsonb
) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid := auth.uid(); v_actor_role text; v_target_role text;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF p_role NOT IN ('admin','member') THEN RAISE EXCEPTION 'Invalid role'; END IF;
 SELECT role INTO v_actor_role FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid;
 SELECT role INTO v_target_role FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 IF v_actor_role<>'owner' OR v_target_role IS NULL OR v_target_role='owner' THEN RAISE EXCEPTION 'Only the owner can manage administrators'; END IF;
 IF jsonb_typeof(coalesce(p_permissions,'{}'::jsonb))<>'object' THEN RAISE EXCEPTION 'Permissions must be an object'; END IF;
 UPDATE public.conversation_members SET role=p_role, admin_permissions=coalesce(p_permissions,'{}'::jsonb)
 WHERE conversation_id=p_conversation_id AND user_id=p_user_id;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,target_user_id,action,details)
 VALUES(p_conversation_id,v_uid,p_user_id,'role_changed',jsonb_build_object('role',p_role,'permissions',p_permissions));
END $$;

CREATE OR REPLACE FUNCTION public.set_topic_closed(p_topic_id uuid,p_closed boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=auth.uid(); v_conversation uuid; v_role text;
BEGIN
 SELECT conversation_id INTO v_conversation FROM public.conversation_topics WHERE id=p_topic_id;
 SELECT role INTO v_role FROM public.conversation_members WHERE conversation_id=v_conversation AND user_id=v_uid;
 IF v_uid IS NULL OR v_role NOT IN ('owner','admin') THEN RAISE EXCEPTION 'Administrator permission required'; END IF;
 UPDATE public.conversation_topics SET is_closed=coalesce(p_closed,false) WHERE id=p_topic_id;
 INSERT INTO public.conversation_admin_audit(conversation_id,actor_id,action,details)
 VALUES(v_conversation,v_uid,'topic_closed',jsonb_build_object('topic_id',p_topic_id,'closed',p_closed));
END $$;

GRANT EXECUTE ON FUNCTION public.create_conversation_topic(uuid,text,text,text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_conversation_admin_role(uuid,uuid,text,jsonb) TO authenticated;
GRANT EXECUTE ON FUNCTION public.set_topic_closed(uuid,boolean) TO authenticated;
REVOKE ALL ON FUNCTION public.create_conversation_topic(uuid,text,text,text) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.set_conversation_admin_role(uuid,uuid,text,jsonb) FROM PUBLIC,anon;
REVOKE ALL ON FUNCTION public.set_topic_closed(uuid,boolean) FROM PUBLIC,anon;
