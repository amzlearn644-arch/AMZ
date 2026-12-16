ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS profile_photo_visibility text NOT NULL DEFAULT 'everyone',
  ADD COLUMN IF NOT EXISTS typing_visibility text NOT NULL DEFAULT 'contacts',
  ADD COLUMN IF NOT EXISTS read_receipts_enabled boolean NOT NULL DEFAULT true;

DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conrelid = 'public.profiles'::regclass
      AND conname = 'profiles_profile_photo_visibility_check'
  ) THEN
    ALTER TABLE public.profiles
      ADD CONSTRAINT profiles_profile_photo_visibility_check
      CHECK (profile_photo_visibility IN ('everyone', 'contacts', 'nobody'));
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conrelid = 'public.profiles'::regclass
      AND conname = 'profiles_typing_visibility_check'
  ) THEN
    ALTER TABLE public.profiles
      ADD CONSTRAINT profiles_typing_visibility_check
      CHECK (typing_visibility IN ('everyone', 'contacts', 'nobody'));
  END IF;
END $$;

GRANT SELECT (profile_photo_visibility, typing_visibility, read_receipts_enabled)
  ON TABLE public.profiles TO authenticated;
GRANT UPDATE (profile_photo_visibility, typing_visibility, read_receipts_enabled)
  ON TABLE public.profiles TO authenticated;

DROP POLICY IF EXISTS "amz chat members can receive realtime" ON realtime.messages;
CREATE POLICY "amz chat members can receive realtime"
  ON realtime.messages
  FOR SELECT
  TO authenticated
  USING (
    extension IN ('presence', 'broadcast')
    AND EXISTS (
      SELECT 1
      FROM public.conversation_members cm
      WHERE cm.user_id = (SELECT auth.uid())
        AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
    )
  );

DROP POLICY IF EXISTS "amz chat members can send realtime" ON realtime.messages;
CREATE POLICY "amz chat members can send realtime"
  ON realtime.messages
  FOR INSERT
  TO authenticated
  WITH CHECK (
    extension IN ('presence', 'broadcast')
    AND EXISTS (
      SELECT 1
      FROM public.conversation_members cm
      WHERE cm.user_id = (SELECT auth.uid())
        AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
    )
  );

NOTIFY pgrst, 'reload schema';
