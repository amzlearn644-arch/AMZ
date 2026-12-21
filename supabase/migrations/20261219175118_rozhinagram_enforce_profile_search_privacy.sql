-- Restrict direct profile discovery when a user disables search visibility.
DROP POLICY IF EXISTS "Profiles are visible to signed-in users" ON public.profiles;
DROP POLICY IF EXISTS "Profiles visible to searchable users and shared conversation members" ON public.profiles;
CREATE POLICY "Profiles visible to searchable users and shared conversation members"
ON public.profiles
FOR SELECT
TO authenticated
USING (
    id = (SELECT auth.uid())
    OR is_searchable IS TRUE
    OR EXISTS (
        SELECT 1
        FROM public.conversation_members viewer
        JOIN public.conversation_members target
          ON target.conversation_id = viewer.conversation_id
        WHERE viewer.user_id = (SELECT auth.uid())
          AND target.user_id = profiles.id
    )
);
