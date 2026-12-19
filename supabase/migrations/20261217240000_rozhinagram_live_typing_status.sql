CREATE TABLE IF NOT EXISTS public.chat_typing_status (
 conversation_id uuid NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 display_name text NOT NULL DEFAULT 'کاربر',
 is_typing boolean NOT NULL DEFAULT false,
 updated_at timestamptz NOT NULL DEFAULT now(),
 PRIMARY KEY(conversation_id,user_id)
);
CREATE INDEX IF NOT EXISTS chat_typing_status_fresh_idx
 ON public.chat_typing_status(conversation_id,updated_at DESC) WHERE is_typing=true;
ALTER TABLE public.chat_typing_status ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Conversation members can read typing status" ON public.chat_typing_status;
CREATE POLICY "Conversation members can read typing status" ON public.chat_typing_status
 FOR SELECT TO authenticated
 USING (private.is_conversation_member(conversation_id));
DROP POLICY IF EXISTS "Members update their own typing status" ON public.chat_typing_status;
CREATE POLICY "Members update their own typing status" ON public.chat_typing_status
 FOR INSERT TO authenticated
 WITH CHECK (user_id=(SELECT auth.uid()) AND private.is_conversation_member(conversation_id));
DROP POLICY IF EXISTS "Members maintain their own typing status" ON public.chat_typing_status;
CREATE POLICY "Members maintain their own typing status" ON public.chat_typing_status
 FOR UPDATE TO authenticated
 USING (user_id=(SELECT auth.uid()) AND private.is_conversation_member(conversation_id))
 WITH CHECK (user_id=(SELECT auth.uid()) AND private.is_conversation_member(conversation_id));
GRANT SELECT,INSERT,UPDATE ON public.chat_typing_status TO authenticated;
REVOKE ALL ON public.chat_typing_status FROM anon;
SELECT cron.schedule('rozhinagram-clean-typing-status','*/5 * * * *',
 $$DELETE FROM public.chat_typing_status WHERE updated_at < now() - interval '1 minute'$$
) WHERE NOT EXISTS (SELECT 1 FROM cron.job WHERE jobname='rozhinagram-clean-typing-status');
