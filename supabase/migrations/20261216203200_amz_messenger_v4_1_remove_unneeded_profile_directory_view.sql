-- Drop the temporary profile view because Supabase flags its owner-privileged
-- execution as a SECURITY DEFINER view. Profile API privacy stays deferred
-- until the app has a minimum-supported-version gate for legacy clients.
DROP VIEW IF EXISTS public.profile_directory;
