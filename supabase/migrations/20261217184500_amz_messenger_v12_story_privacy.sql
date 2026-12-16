DROP POLICY IF EXISTS "Active stories are visible to signed-in users" ON public.stories;
CREATE POLICY "Active stories respect audience and blocks" ON public.stories FOR SELECT TO authenticated USING (
 expires_at>now()
 AND NOT EXISTS(SELECT 1 FROM public.user_blocks b WHERE (b.blocker_id=(SELECT auth.uid()) AND b.blocked_id=stories.user_id) OR (b.blocker_id=stories.user_id AND b.blocked_id=(SELECT auth.uid())))
 AND (user_id=(SELECT auth.uid()) OR audience='everyone'
 OR (audience='selected' AND (SELECT auth.uid())=ANY(allowed_user_ids))
 OR (audience='contacts' AND EXISTS(SELECT 1 FROM public.conversation_members a JOIN public.conversation_members b ON a.conversation_id=b.conversation_id WHERE a.user_id=stories.user_id AND b.user_id=(SELECT auth.uid()) AND a.user_id<>b.user_id))
 OR (audience='close_friends' AND EXISTS(SELECT 1 FROM public.story_close_friends cf WHERE cf.owner_id=stories.user_id AND cf.friend_id=(SELECT auth.uid()))))));

DROP POLICY IF EXISTS "Users can read active story media" ON storage.objects;
CREATE POLICY "Users can read active story media respecting audience" ON storage.objects FOR SELECT TO authenticated
 USING(bucket_id='amz-stories' AND EXISTS(SELECT 1 FROM public.stories s WHERE s.media_path=objects.name AND s.expires_at>now()
 AND (s.user_id=(SELECT auth.uid()) OR s.audience='everyone'
 OR (s.audience='selected' AND (SELECT auth.uid())=ANY(s.allowed_user_ids))
 OR (s.audience='contacts' AND EXISTS(SELECT 1 FROM public.conversation_members a JOIN public.conversation_members b ON a.conversation_id=b.conversation_id WHERE a.user_id=s.user_id AND b.user_id=(SELECT auth.uid()) AND a.user_id<>b.user_id))
 OR (s.audience='close_friends' AND EXISTS(SELECT 1 FROM public.story_close_friends cf WHERE cf.owner_id=s.user_id AND cf.friend_id=(SELECT auth.uid())))));
NOTIFY pgrst,'reload schema';