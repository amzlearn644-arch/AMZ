CREATE OR REPLACE FUNCTION private.can_view_story(p_owner uuid,p_audience text,p_allowed uuid[])
RETURNS boolean LANGUAGE sql STABLE SECURITY DEFINER SET search_path=''
AS $$
 SELECT (SELECT auth.uid()) IS NOT NULL AND (
  p_owner=(SELECT auth.uid()) OR (
   NOT EXISTS(SELECT 1 FROM public.user_blocks b WHERE
    (b.blocker_id=(SELECT auth.uid()) AND b.blocked_id=p_owner)
    OR (b.blocker_id=p_owner AND b.blocked_id=(SELECT auth.uid())))
   AND CASE p_audience
    WHEN 'everyone' THEN true
    WHEN 'selected' THEN (SELECT auth.uid())=ANY(coalesce(p_allowed,'{}'::uuid[]))
    WHEN 'contacts' THEN EXISTS(SELECT 1 FROM public.conversation_members a JOIN public.conversation_members c ON a.conversation_id=c.conversation_id WHERE a.user_id=p_owner AND c.user_id=(SELECT auth.uid()) AND a.user_id<>c.user_id)
    WHEN 'close_friends' THEN EXISTS(SELECT 1 FROM public.story_close_friends cf WHERE cf.owner_id=p_owner AND cf.friend_id=(SELECT auth.uid()))
    ELSE false END
  )
 )
$$;
REVOKE ALL ON FUNCTION private.can_view_story(uuid,text,uuid[]) FROM PUBLIC,anon,authenticated;

DROP POLICY IF EXISTS "Active stories are visible to signed-in users" ON public.stories;
DROP POLICY IF EXISTS "Active stories respect audience and blocks" ON public.stories;
CREATE POLICY "Active stories respect audience and blocks" ON public.stories FOR SELECT TO authenticated
 USING(expires_at>now() AND private.can_view_story(user_id,audience,allowed_user_ids));

DROP POLICY IF EXISTS "Users can read active story media" ON storage.objects;
DROP POLICY IF EXISTS "Users can read active story media respecting audience" ON storage.objects;
CREATE POLICY "Users can read active story media respecting audience" ON storage.objects FOR SELECT TO authenticated
 USING(bucket_id='amz-stories' AND EXISTS(
  SELECT 1 FROM public.stories s WHERE s.media_path=objects.name AND s.expires_at>now()
   AND private.can_view_story(s.user_id,s.audience,s.allowed_user_ids)
 ));
NOTIFY pgrst,'reload schema';