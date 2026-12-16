-- AMZ Messenger v0.4.0: message edit history and API-level profile privacy.
-- The profile_directory view exposes only privacy-filtered profile fields.
-- Direct reads from profiles are restricted to the account owner.

CREATE TABLE IF NOT EXISTS public.message_edit_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id uuid NOT NULL REFERENCES public.messages(id) ON DELETE CASCADE,
    editor_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    old_body text NOT NULL,
    new_body text NOT NULL,
    edited_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT message_edit_history_old_body_length CHECK (char_length(old_body) <= 10000),
    CONSTRAINT message_edit_history_new_body_length CHECK (char_length(new_body) <= 10000)
);

CREATE INDEX IF NOT EXISTS message_edit_history_message_edited_idx
    ON public.message_edit_history (message_id, edited_at DESC);

ALTER TABLE public.message_edit_history ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Conversation members can read message edit history"
    ON public.message_edit_history;
CREATE POLICY "Conversation members can read message edit history"
    ON public.message_edit_history
    FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.messages m
            JOIN public.conversation_members cm
              ON cm.conversation_id = m.conversation_id
            WHERE m.id = message_edit_history.message_id
              AND cm.user_id = (SELECT auth.uid())
        )
    );

GRANT SELECT ON public.message_edit_history TO authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.message_edit_history FROM anon, authenticated;

CREATE OR REPLACE FUNCTION private.capture_message_edit_history()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
    IF OLD.body IS DISTINCT FROM NEW.body
       AND OLD.deleted_at IS NULL
       AND NEW.deleted_at IS NULL THEN
        INSERT INTO public.message_edit_history (
            message_id, editor_id, old_body, new_body, edited_at
        )
        VALUES (
            NEW.id,
            COALESCE(auth.uid(), NEW.sender_id),
            OLD.body,
            NEW.body,
            COALESCE(NEW.edited_at, now())
        );
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION private.capture_message_edit_history() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS capture_message_edit_history ON public.messages;
CREATE TRIGGER capture_message_edit_history
AFTER UPDATE OF body ON public.messages
FOR EACH ROW
EXECUTE FUNCTION private.capture_message_edit_history();

-- Remove broad profile-table reads from the Data API.
DROP POLICY IF EXISTS "Profiles are visible to signed-in users" ON public.profiles;
DROP POLICY IF EXISTS "Users can view own profile" ON public.profiles;
CREATE POLICY "Users can view own profile"
    ON public.profiles
    FOR SELECT
    TO authenticated
    USING ((SELECT auth.uid()) = id);

-- The view intentionally runs with its owner privileges so it can return a
-- privacy-filtered directory while the underlying profiles table remains private.
CREATE OR REPLACE VIEW public.profile_directory
WITH (security_barrier = true)
AS
SELECT
    p.id,
    p.username,
    p.display_name,
    p.bio,
    CASE
        WHEN p.id = (SELECT auth.uid())
          OR p.profile_photo_visibility = 'everyone'
          OR (
              p.profile_photo_visibility = 'contacts'
              AND EXISTS (
                  SELECT 1
                  FROM public.conversation_members mine
                  JOIN public.conversation_members peer
                    ON peer.conversation_id = mine.conversation_id
                  JOIN public.conversations c
                    ON c.id = mine.conversation_id
                  WHERE mine.user_id = (SELECT auth.uid())
                    AND peer.user_id = p.id
                    AND c.conversation_type = 'direct'
              )
          )
        THEN p.avatar_url
        ELSE NULL
    END AS avatar_url,
    CASE
        WHEN p.id = (SELECT auth.uid())
          OR p.last_seen_visibility = 'everyone'
          OR (
              p.last_seen_visibility = 'contacts'
              AND EXISTS (
                  SELECT 1
                  FROM public.conversation_members mine
                  JOIN public.conversation_members peer
                    ON peer.conversation_id = mine.conversation_id
                  JOIN public.conversations c
                    ON c.id = mine.conversation_id
                  WHERE mine.user_id = (SELECT auth.uid())
                    AND peer.user_id = p.id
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
FROM public.profiles p;

REVOKE ALL ON public.profile_directory FROM PUBLIC, anon;
GRANT SELECT ON public.profile_directory TO authenticated;

NOTIFY pgrst, 'reload schema';
