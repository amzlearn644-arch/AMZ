-- AMZ Messenger v0.5.0: anonymous polls and expiring messages.
ALTER TABLE public.messages
    ADD COLUMN IF NOT EXISTS expires_at timestamptz;

ALTER TABLE public.messages
    DROP CONSTRAINT IF EXISTS messages_message_type_check;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_message_type_check
    CHECK (message_type = ANY (ARRAY['text','file','voice','system','image','video','poll']::text[]));

ALTER TABLE public.messages
    DROP CONSTRAINT IF EXISTS messages_expires_after_created_at;
ALTER TABLE public.messages
    ADD CONSTRAINT messages_expires_after_created_at
    CHECK (
        expires_at IS NULL
        OR (
            expires_at > created_at
            AND expires_at <= created_at + interval '7 days'
        )
    );

CREATE INDEX IF NOT EXISTS messages_conversation_expires_idx
    ON public.messages (conversation_id, expires_at)
    WHERE expires_at IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.message_polls (
    message_id uuid PRIMARY KEY REFERENCES public.messages(id) ON DELETE CASCADE,
    allow_multiple boolean NOT NULL DEFAULT false,
    is_closed boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.message_poll_options (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    message_id uuid NOT NULL REFERENCES public.message_polls(message_id) ON DELETE CASCADE,
    option_text text NOT NULL CHECK (char_length(btrim(option_text)) BETWEEN 1 AND 100),
    position smallint NOT NULL CHECK (position BETWEEN 1 AND 10),
    UNIQUE (message_id, position),
    UNIQUE (message_id, id)
);

CREATE UNIQUE INDEX IF NOT EXISTS message_poll_options_unique_text_idx
    ON public.message_poll_options (message_id, lower(btrim(option_text)));

CREATE TABLE IF NOT EXISTS public.message_poll_votes (
    message_id uuid NOT NULL REFERENCES public.message_polls(message_id) ON DELETE CASCADE,
    option_id uuid NOT NULL REFERENCES public.message_poll_options(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (option_id, user_id)
);

CREATE INDEX IF NOT EXISTS message_poll_votes_message_idx
    ON public.message_poll_votes (message_id);

ALTER TABLE public.message_polls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_poll_options ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.message_poll_votes ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Conversation members read polls" ON public.message_polls;
CREATE POLICY "Conversation members read polls"
    ON public.message_polls FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.messages m
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            WHERE m.id = message_polls.message_id
              AND cm.user_id = (SELECT auth.uid())
        )
    );

DROP POLICY IF EXISTS "Poll sender creates poll metadata" ON public.message_polls;
CREATE POLICY "Poll sender creates poll metadata"
    ON public.message_polls FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.messages m
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            WHERE m.id = message_polls.message_id
              AND m.sender_id = (SELECT auth.uid())
              AND m.message_type = 'poll'
              AND cm.user_id = (SELECT auth.uid())
        )
    );

DROP POLICY IF EXISTS "Conversation members read poll options" ON public.message_poll_options;
CREATE POLICY "Conversation members read poll options"
    ON public.message_poll_options FOR SELECT TO authenticated
    USING (
        EXISTS (
            SELECT 1
            FROM public.message_polls p
            JOIN public.messages m ON m.id = p.message_id
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            WHERE p.message_id = message_poll_options.message_id
              AND cm.user_id = (SELECT auth.uid())
        )
    );

DROP POLICY IF EXISTS "Poll creator adds options" ON public.message_poll_options;
CREATE POLICY "Poll creator adds options"
    ON public.message_poll_options FOR INSERT TO authenticated
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM public.messages m
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            WHERE m.id = message_poll_options.message_id
              AND m.sender_id = (SELECT auth.uid())
              AND m.message_type = 'poll'
              AND cm.user_id = (SELECT auth.uid())
        )
    );

-- Vote identities are private; authenticated clients may not SELECT vote rows.
-- Counts and the current user's own selections are returned by a protected RPC.
REVOKE ALL ON TABLE public.message_poll_votes FROM PUBLIC, anon, authenticated;
GRANT INSERT, DELETE ON TABLE public.message_poll_votes TO authenticated;

DROP POLICY IF EXISTS "Members vote as themselves" ON public.message_poll_votes;
CREATE POLICY "Members vote as themselves"
    ON public.message_poll_votes FOR INSERT TO authenticated
    WITH CHECK (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.message_polls p
            JOIN public.messages m ON m.id = p.message_id
            JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
            JOIN public.message_poll_options o
              ON o.id = message_poll_votes.option_id
             AND o.message_id = p.message_id
            WHERE p.message_id = message_poll_votes.message_id
              AND p.is_closed = false
              AND cm.user_id = (SELECT auth.uid())
        )
    );

DROP POLICY IF EXISTS "Users remove own poll votes" ON public.message_poll_votes;
CREATE POLICY "Users remove own poll votes"
    ON public.message_poll_votes FOR DELETE TO authenticated
    USING (
        user_id = (SELECT auth.uid())
        AND EXISTS (
            SELECT 1
            FROM public.message_polls p
            WHERE p.message_id = message_poll_votes.message_id
              AND p.is_closed = false
        )
    );

GRANT SELECT, INSERT ON public.message_polls TO authenticated;
GRANT SELECT, INSERT ON public.message_poll_options TO authenticated;

CREATE OR REPLACE FUNCTION private.enforce_message_poll_vote()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
DECLARE
    v_allow_multiple boolean;
    v_is_closed boolean;
BEGIN
    SELECT p.allow_multiple, p.is_closed
      INTO v_allow_multiple, v_is_closed
    FROM public.message_polls p
    WHERE p.message_id = NEW.message_id
    FOR UPDATE;

    IF NOT FOUND OR v_is_closed THEN
        RAISE EXCEPTION 'این نظرسنجی بسته شده یا وجود ندارد.'
            USING ERRCODE = 'check_violation';
    END IF;

    IF NOT v_allow_multiple THEN
        PERFORM pg_catalog.pg_advisory_xact_lock(
            pg_catalog.hashtextextended(NEW.message_id::text || ':' || NEW.user_id::text, 0)
        );
        DELETE FROM public.message_poll_votes
        WHERE message_id = NEW.message_id
          AND user_id = NEW.user_id;
    END IF;

    RETURN NEW;
END;
$function$;

REVOKE ALL ON FUNCTION private.enforce_message_poll_vote() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS enforce_message_poll_vote ON public.message_poll_votes;
CREATE TRIGGER enforce_message_poll_vote
BEFORE INSERT ON public.message_poll_votes
FOR EACH ROW EXECUTE FUNCTION private.enforce_message_poll_vote();

CREATE OR REPLACE FUNCTION public.create_message_poll(
    p_conversation_id uuid,
    p_question text,
    p_options jsonb,
    p_allow_multiple boolean DEFAULT false
)
RETURNS uuid
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = ''
AS $function$
DECLARE
    v_message_id uuid;
    v_option text;
    v_position smallint := 0;
BEGIN
    IF (SELECT auth.uid()) IS NULL THEN
        RAISE EXCEPTION 'برای ساخت نظرسنجی باید وارد حساب شوی.'
            USING ERRCODE = 'insufficient_privilege';
    END IF;

    IF char_length(btrim(p_question)) NOT BETWEEN 3 AND 300 THEN
        RAISE EXCEPTION 'پرسش نظرسنجی باید بین ۳ تا ۳۰۰ نویسه باشد.'
            USING ERRCODE = 'check_violation';
    END IF;

    IF p_options IS NULL OR jsonb_typeof(p_options) IS DISTINCT FROM 'array' THEN
        RAISE EXCEPTION 'فهرست گزینه‌ها معتبر نیست.'
            USING ERRCODE = 'check_violation';
    END IF;

    IF jsonb_array_length(p_options) NOT BETWEEN 2 AND 10 THEN
        RAISE EXCEPTION 'نظرسنجی باید بین ۲ تا ۱۰ گزینه داشته باشد.'
            USING ERRCODE = 'check_violation';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM jsonb_array_elements_text(p_options) AS x(value)
        GROUP BY lower(btrim(value))
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'گزینه‌های تکراری مجاز نیستند.'
            USING ERRCODE = 'check_violation';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM jsonb_array_elements_text(p_options) AS x(value)
        WHERE char_length(btrim(value)) NOT BETWEEN 1 AND 100
    ) THEN
        RAISE EXCEPTION 'طول هر گزینه باید بین ۱ تا ۱۰۰ نویسه باشد.'
            USING ERRCODE = 'check_violation';
    END IF;

    INSERT INTO public.messages (conversation_id, sender_id, body, message_type)
    VALUES ((p_conversation_id), (SELECT auth.uid()), btrim(p_question), 'poll')
    RETURNING id INTO v_message_id;

    INSERT INTO public.message_polls (message_id, allow_multiple)
    VALUES (v_message_id, COALESCE(p_allow_multiple, false));

    FOR v_option IN
        SELECT btrim(value)
        FROM jsonb_array_elements_text(p_options) AS x(value)
    LOOP
        v_position := v_position + 1;
        INSERT INTO public.message_poll_options (message_id, option_text, position)
        VALUES (v_message_id, v_option, v_position);
    END LOOP;

    RETURN v_message_id;
END;
$function$;

REVOKE ALL ON FUNCTION public.create_message_poll(uuid, text, jsonb, boolean) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_message_poll(uuid, text, jsonb, boolean) TO authenticated;

CREATE OR REPLACE FUNCTION public.get_message_poll_state(p_message_id uuid)
RETURNS TABLE (
    allow_multiple boolean,
    is_closed boolean,
    option_id uuid,
    option_text text,
    vote_count bigint,
    my_vote boolean
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
BEGIN
    IF (SELECT auth.uid()) IS NULL OR NOT EXISTS (
        SELECT 1
        FROM public.messages m
        JOIN public.conversation_members cm ON cm.conversation_id = m.conversation_id
        WHERE m.id = p_message_id
          AND cm.user_id = (SELECT auth.uid())
          AND (m.expires_at IS NULL OR m.expires_at > pg_catalog.statement_timestamp())
    ) THEN
        RAISE EXCEPTION 'به این نظرسنجی دسترسی نداری.'
            USING ERRCODE = 'insufficient_privilege';
    END IF;

    RETURN QUERY
    SELECT
        p.allow_multiple,
        p.is_closed,
        o.id,
        o.option_text,
        count(v.option_id)::bigint,
        COALESCE(bool_or(v.user_id = (SELECT auth.uid())), false)
    FROM public.message_polls p
    JOIN public.message_poll_options o ON o.message_id = p.message_id
    LEFT JOIN public.message_poll_votes v
      ON v.message_id = p.message_id
     AND v.option_id = o.id
    WHERE p.message_id = p_message_id
    GROUP BY p.allow_multiple, p.is_closed, o.id, o.option_text, o.position
    ORDER BY o.position;
END;
$function$;

REVOKE ALL ON FUNCTION public.get_message_poll_state(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_message_poll_state(uuid) TO authenticated;

-- Expired messages are hidden at the database layer for every client.
DROP POLICY IF EXISTS "Members can view messages" ON public.messages;
CREATE POLICY "Members can view messages"
    ON public.messages FOR SELECT TO authenticated
    USING (
        (expires_at IS NULL OR expires_at > pg_catalog.statement_timestamp())
        AND EXISTS (
            SELECT 1
            FROM public.conversation_members cm
            WHERE cm.conversation_id = messages.conversation_id
              AND cm.user_id = (SELECT auth.uid())
        )
    );

-- Physical cleanup is opportunistic per conversation; quiet conversations are
-- still protected by the SELECT policy even before their rows are purged.
CREATE OR REPLACE FUNCTION private.cleanup_expired_conversation_messages()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $function$
BEGIN
    DELETE FROM public.messages
    WHERE conversation_id = NEW.conversation_id
      AND expires_at IS NOT NULL
      AND expires_at <= pg_catalog.statement_timestamp();
    RETURN NEW;
END;
$function$;

REVOKE ALL ON FUNCTION private.cleanup_expired_conversation_messages() FROM PUBLIC, anon, authenticated;

DROP TRIGGER IF EXISTS cleanup_expired_conversation_messages ON public.messages;
CREATE TRIGGER cleanup_expired_conversation_messages
AFTER INSERT ON public.messages
FOR EACH ROW EXECUTE FUNCTION private.cleanup_expired_conversation_messages();

NOTIFY pgrst, 'reload schema';
