-- Personal Saved Messages notes and private attachment storage.
CREATE TABLE IF NOT EXISTS public.saved_notes (
 id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
 user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
 body text NOT NULL DEFAULT '',
 attachment_path text,
 attachment_name text,
 attachment_mime text,
 attachment_size bigint,
 created_at timestamptz NOT NULL DEFAULT now(),
 CONSTRAINT saved_notes_content_check CHECK (char_length(body) <= 10000),
 CONSTRAINT saved_notes_has_content CHECK (length(btrim(body)) > 0 OR attachment_path IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS saved_notes_owner_created_idx
 ON public.saved_notes(user_id, created_at DESC);
ALTER TABLE public.saved_notes ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Users manage their own saved notes" ON public.saved_notes;
CREATE POLICY "Users manage their own saved notes" ON public.saved_notes
 FOR ALL TO authenticated USING (user_id = (SELECT auth.uid()))
 WITH CHECK (user_id = (SELECT auth.uid()));
GRANT SELECT, INSERT, UPDATE, DELETE ON public.saved_notes TO authenticated;

INSERT INTO storage.buckets(id,name,public,file_size_limit)
VALUES ('amz-saved-notes','amz-saved-notes',false,52428800)
ON CONFLICT (id) DO UPDATE SET public=false,file_size_limit=52428800;

DROP POLICY IF EXISTS "Users read own saved note files" ON storage.objects;
CREATE POLICY "Users read own saved note files" ON storage.objects
 FOR SELECT TO authenticated USING (
  bucket_id='amz-saved-notes' AND (storage.foldername(name))[1]=(SELECT auth.uid())::text
);
DROP POLICY IF EXISTS "Users upload own saved note files" ON storage.objects;
CREATE POLICY "Users upload own saved note files" ON storage.objects
 FOR INSERT TO authenticated WITH CHECK (
  bucket_id='amz-saved-notes' AND (storage.foldername(name))[1]=(SELECT auth.uid())::text
);
DROP POLICY IF EXISTS "Users delete own saved note files" ON storage.objects;
CREATE POLICY "Users delete own saved note files" ON storage.objects
 FOR DELETE TO authenticated USING (
  bucket_id='amz-saved-notes' AND (storage.foldername(name))[1]=(SELECT auth.uid())::text
);
