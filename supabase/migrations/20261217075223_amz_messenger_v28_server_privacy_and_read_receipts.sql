-- AMZ Messenger v0.6.2: server-enforced profile privacy, private avatars,
-- and atomic conversation read receipts.

CREATE OR REPLACE FUNCTION public.get_profile_view(p_user_id uuid)
RETURNS TABLE (
    id uuid,
    username text,
    display_name text,
    avatar_url text,
    bio text,
    last_seen_at timestamptz,
    last_seen_visibility text,
    profile_photo_visibility text,
    typing_visibility text,
    read_receipts_enabled boolean,
    public_key text
)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $function$
    SELECT
        p.id,
        p.username,
        p.display_name,
        p.avatar_url,
        p.bio,
        CASE
            WHEN p.id = (SELECT auth.uid())
              OR p.last_seen_visibility = 'everyone'
              OR (
                    p.last_seen_visibility = 'contacts'
                    AND EXISTS (
                        SELECT 1
                        FROM public.conversation_members viewer
                        JOIN public.conversation_members owner
                          ON owner.conversation_id = viewer.conversation_id
                        JOIN public.conversations c
                          ON c.id = viewer.conversation_id
                        WHERE viewer.user_id = (SELECT auth.uid())
                          AND owner.user_id = p.id
                          AND c.conversation_type = 'direct'
                    )
                 )
            THEN p.last_seen_at
            ELSE NULL
        END AS last_seen_at,
        p.last_seen_visibility,
        p.profile_photo_visibility,
        p.typing_visibility,
        p.read_receipts_enabled,
        p.public_key
    FROM public.profiles p
    WHERE p.id = p_user_id
      AND (SELECT auth.uid()) IS NOT NULL;
$function$;

REVOKE ALL ON FUNCTION public.get_profile_view(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_profile_view(uuid) TO authenticated;

-- Last-seen values may only be retrieved through the privacy-aware RPC.
REVOKE SELECT ON TABLE public.profiles FROM authenticated;
GRANT SELECT (
    id, username, display_name, avatar_url, bio,
    last_seen_visibility, profile_photo_visibility,
    typing_visibility, read_receipts_enabled, public_key
) ON TABLE public.profiles TO authenticated;

-- Normalize previously persisted public URLs into private Storage object paths.
UPDATE public.profiles
SET avatar_url = regexp_replace(
    avatar_url,
    '^https?://[^/]+/storage/v1/object/public/amz-avatars/',
    ''
)
WHERE avatar_url ~ '^https?://[^/]+/storage/v1/object/public/amz-avatars/';

UPDATE storage.buckets
SET public = false
WHERE id = 'amz-avatars';

DROP POLICY IF EXISTS "Anyone can view public avatars" ON storage.objects;
DROP POLICY IF EXISTS "Users can read permitted avatars" ON storage.objects;

CREATE POLICY "Users can read permitted avatars"
ON storage.objects
FOR SELECT
TO authenticated
USING (
    bucket_id = 'amz-avatars'
    AND EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id::text = (storage.foldername(objects.name))[1]
          AND (
                p.id = (SELECT auth.uid())
                OR p.profile_photo_visibility = 'everyone'
                OR (
                    p.profile_photo_visibility = 'contacts'
                    AND EXISTS (
                        SELECT 1
                        FROM public.conversation_members viewer
                        JOIN public.conversation_members owner
                          ON owner.conversation_id = viewer.conversation_id
                        JOIN public.conversations c
                          ON c.id = viewer.conversation_id
                        WHERE viewer.user_id = (SELECT auth.uid())
                          AND owner.user_id = p.id
                          AND c.conversation_type = 'direct'
                    )
                )
          )
    )
);

-- Advance the member read cursor and upsert receipts for every incoming message.
CREATE OR REPLACE FUNCTION public.mark_conversation_read(p_conversation_id uuid)
RETURNS void
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $function$
DECLARE
    v_uid uuid := (SELECT auth.uid());
    v_now timestamptz := statement_timestamp();
    v_receipts_enabled boolean;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;

    PERFORM 1
    FROM public.conversation_members cm
    WHERE cm.conversation_id = p_conversation_id
      AND cm.user_id = v_uid;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Conversation membership required';
    END IF;

    UPDATE public.conversation_members
    SET last_read_at = v_now
    WHERE conversation_id = p_conversation_id
      AND user_id = v_uid;

    SELECT p.read_receipts_enabled
    INTO v_receipts_enabled
    FROM public.profiles p
    WHERE p.id = v_uid;

    IF COALESCE(v_receipts_enabled, true) THEN
        INSERT INTO public.message_read_receipts(message_id, user_id, read_at)
        SELECT m.id, v_uid, v_now
        FROM public.messages m
        WHERE m.conversation_id = p_conversation_id
          AND m.sender_id <> v_uid
          AND m.created_at <= v_now
        ON CONFLICT (message_id, user_id)
        DO UPDATE SET read_at = EXCLUDED.read_at;
    END IF;
END;
$function$;

REVOKE ALL ON FUNCTION public.mark_conversation_read(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.mark_conversation_read(uuid) TO authenticated;

DROP POLICY IF EXISTS "Users add their own read receipts"
ON public.message_read_receipts;

CREATE POLICY "Users add their own read receipts"
ON public.message_read_receipts
FOR INSERT
TO authenticated
WITH CHECK (
    user_id = (SELECT auth.uid())
    AND EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id = (SELECT auth.uid())
          AND p.read_receipts_enabled = true
    )
    AND EXISTS (
        SELECT 1
        FROM public.messages m
        WHERE m.id = message_read_receipts.message_id
          AND private.is_conversation_member(m.conversation_id)
    )
);

-- Typing writes require the sender's own visibility policy.
DROP POLICY IF EXISTS "amz chat members can send realtime" ON realtime.messages;

CREATE POLICY "amz chat members can send realtime"
ON realtime.messages
FOR INSERT TO authenticated
WITH CHECK (
    (
        extension = 'broadcast'
        AND EXISTS (
            SELECT 1
            FROM public.conversation_members cm
            WHERE cm.user_id = (SELECT auth.uid())
              AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
        )
    )
    OR
    (
        extension = 'presence'
        AND EXISTS (
            SELECT 1
            FROM public.profiles p
            JOIN public.conversation_members cm ON cm.user_id = p.id
            JOIN public.conversations c ON c.id = cm.conversation_id
            WHERE p.id = (SELECT auth.uid())
              AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
              AND (
                    p.typing_visibility = 'everyone'
                    OR (p.typing_visibility = 'contacts' AND c.conversation_type = 'direct')
              )
        )
    )
);

DROP POLICY IF EXISTS "amz global users can send presence" ON realtime.messages;

CREATE POLICY "amz global users can send presence"
ON realtime.messages
FOR INSERT TO authenticated
WITH CHECK (
    extension = 'presence'
    AND (SELECT realtime.topic()) = 'amz:presence:global'
    AND EXISTS (
        SELECT 1
        FROM public.profiles p
        WHERE p.id = (SELECT auth.uid())
          AND p.last_seen_visibility = 'everyone'
    )
);

NOTIFY pgrst, 'reload schema';
