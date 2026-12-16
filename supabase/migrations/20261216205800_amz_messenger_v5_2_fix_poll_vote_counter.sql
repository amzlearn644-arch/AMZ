-- v0.5.2: make the decrement path in the poll vote counter portable PostgreSQL.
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
        SET vote_count = CASE WHEN vote_count > 0 THEN vote_count - 1 ELSE 0 END
        WHERE id = OLD.option_id
          AND message_id = OLD.message_id;
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$function$;

REVOKE ALL ON FUNCTION private.adjust_poll_option_vote_count() FROM PUBLIC, anon, authenticated;
