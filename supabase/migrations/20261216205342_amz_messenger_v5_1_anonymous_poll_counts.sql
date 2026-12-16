-- v0.5.1: expose aggregate poll counts without revealing voter identities.
ALTER TABLE public.message_poll_options
    ADD COLUMN IF NOT EXISTS vote_count bigint NOT NULL DEFAULT 0;
ALTER TABLE public.message_poll_options
    DROP CONSTRAINT IF EXISTS message_poll_options_vote_count_nonnegative;
ALTER TABLE public.message_poll_options
    ADD CONSTRAINT message_poll_options_vote_count_nonnegative CHECK (vote_count >= 0);

UPDATE public.message_poll_options o
SET vote_count = (
    SELECT count(*)::bigint
    FROM public.message_poll_votes v
    WHERE v.option_id = o.id
);

DROP POLICY IF EXISTS "Conversation members read poll votes" ON public.message_poll_votes;
DROP POLICY IF EXISTS "Users read own poll votes" ON public.message_poll_votes;
CREATE POLICY "Users read own poll votes"
    ON public.message_poll_votes FOR SELECT TO authenticated
    USING (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.messages m
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            WHERE m.id = message_poll_votes.message_id
              AND cm.user_id = (SELECT auth.uid())
        )
    );
GRANT SELECT ON public.message_poll_votes TO authenticated;

CREATE OR REPLACE FUNCTION private.adjust_poll_option_vote_count()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
BEGIN
    IF TG_OP = 'INSERT' THEN
        UPDATE public.message_poll_options
        SET vote_count = vote_count + 1
        WHERE id = NEW.option_id
          AND message_id = NEW.message_id;
        RETURN NEW;
    ELSIF TG_OP = 'DELETE' THEN
        UPDATE public.message_poll_options
        SET vote_count = pg_catalog.greatest(vote_count - 1, 0)
        WHERE id = OLD.option_id
          AND message_id = OLD.message_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$function$;

REVOKE ALL ON FUNCTION private.adjust_poll_option_vote_count() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS adjust_poll_option_vote_count ON public.message_poll_votes;
CREATE TRIGGER adjust_poll_option_vote_count
AFTER INSERT OR DELETE ON public.message_poll_votes
FOR EACH ROW EXECUTE FUNCTION private.adjust_poll_option_vote_count();

DROP FUNCTION IF EXISTS public.get_message_poll_state(uuid);

NOTIFY pgrst, 'reload schema';
