-- Topic-aware message creation for polls and quizzes.
-- The functions intentionally run as SECURITY INVOKER and validate both membership and topic ownership.

CREATE OR REPLACE FUNCTION public.create_message_poll_in_topic(
    p_conversation_id uuid,
    p_question text,
    p_options jsonb,
    p_allow_multiple boolean DEFAULT false,
    p_topic_id uuid DEFAULT NULL
)
RETURNS uuid
LANGUAGE plpgsql
SET search_path TO ''
AS $function$
DECLARE
    v_message_id uuid;
    v_option text;
    v_position smallint := 0;
    v_user_id uuid := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM public.conversation_members cm
        WHERE cm.conversation_id = p_conversation_id AND cm.user_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Not a conversation member' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF p_topic_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM public.conversation_topics t
        WHERE t.id = p_topic_id AND t.conversation_id = p_conversation_id
    ) THEN
        RAISE EXCEPTION 'Topic does not belong to this conversation' USING ERRCODE = 'check_violation';
    END IF;
    IF char_length(btrim(p_question)) NOT BETWEEN 3 AND 300 THEN
        RAISE EXCEPTION 'Invalid poll question' USING ERRCODE = 'check_violation';
    END IF;
    IF p_options IS NULL OR jsonb_typeof(p_options) IS DISTINCT FROM 'array'
       OR jsonb_array_length(p_options) NOT BETWEEN 2 AND 10 THEN
        RAISE EXCEPTION 'Poll needs 2 to 10 options' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements_text(p_options) AS x(value)
        GROUP BY lower(btrim(value)) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate poll options' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements_text(p_options) AS x(value)
        WHERE char_length(btrim(value)) NOT BETWEEN 1 AND 100
    ) THEN
        RAISE EXCEPTION 'Invalid poll option length' USING ERRCODE = 'check_violation';
    END IF;

    INSERT INTO public.messages (conversation_id, sender_id, body, message_type, topic_id)
    VALUES (p_conversation_id, v_user_id, btrim(p_question), 'poll', p_topic_id)
    RETURNING id INTO v_message_id;

    INSERT INTO public.message_polls (message_id, allow_multiple)
    VALUES (v_message_id, COALESCE(p_allow_multiple, false));

    FOR v_option IN
        SELECT btrim(value) FROM jsonb_array_elements_text(p_options) AS x(value)
    LOOP
        v_position := v_position + 1;
        INSERT INTO public.message_poll_options (message_id, option_text, position)
        VALUES (v_message_id, v_option, v_position);
    END LOOP;
    RETURN v_message_id;
END;
$function$;

CREATE OR REPLACE FUNCTION public.create_message_quiz_in_topic(
    p_conversation_id uuid,
    p_question text,
    p_options jsonb,
    p_correct_option_position smallint,
    p_explanation text DEFAULT '',
    p_topic_id uuid DEFAULT NULL
)
RETURNS uuid
LANGUAGE plpgsql
SET search_path TO ''
AS $function$
DECLARE
    v_message_id uuid;
    v_option text;
    v_position smallint := 0;
    v_option_id uuid;
    v_user_id uuid := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM public.conversation_members cm
        WHERE cm.conversation_id = p_conversation_id AND cm.user_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Not a conversation member' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF p_topic_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM public.conversation_topics t
        WHERE t.id = p_topic_id AND t.conversation_id = p_conversation_id
    ) THEN
        RAISE EXCEPTION 'Topic does not belong to this conversation' USING ERRCODE = 'check_violation';
    END IF;
    IF char_length(btrim(p_question)) NOT BETWEEN 3 AND 300 THEN
        RAISE EXCEPTION 'Invalid quiz question' USING ERRCODE = 'check_violation';
    END IF;
    IF p_options IS NULL OR jsonb_typeof(p_options) IS DISTINCT FROM 'array'
       OR jsonb_array_length(p_options) NOT BETWEEN 2 AND 10 THEN
        RAISE EXCEPTION 'Quiz needs 2 to 10 options' USING ERRCODE = 'check_violation';
    END IF;
    IF p_correct_option_position < 1 OR p_correct_option_position > jsonb_array_length(p_options) THEN
        RAISE EXCEPTION 'Invalid correct answer position' USING ERRCODE = 'check_violation';
    END IF;
    IF char_length(coalesce(p_explanation, '')) > 500 THEN
        RAISE EXCEPTION 'Quiz explanation too long' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements_text(p_options) AS x(value)
        GROUP BY lower(btrim(value)) HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate quiz options' USING ERRCODE = 'check_violation';
    END IF;
    IF EXISTS (
        SELECT 1 FROM jsonb_array_elements_text(p_options) AS x(value)
        WHERE char_length(btrim(value)) NOT BETWEEN 1 AND 100
    ) THEN
        RAISE EXCEPTION 'Invalid quiz option length' USING ERRCODE = 'check_violation';
    END IF;

    INSERT INTO public.messages (conversation_id, sender_id, body, message_type, topic_id)
    VALUES (p_conversation_id, v_user_id, btrim(p_question), 'poll', p_topic_id)
    RETURNING id INTO v_message_id;

    INSERT INTO public.message_polls (message_id, allow_multiple, poll_type, explanation, hide_results_until_vote)
    VALUES (v_message_id, false, 'quiz', coalesce(p_explanation, ''), true);

    FOR v_option IN
        SELECT btrim(value) FROM jsonb_array_elements_text(p_options) AS x(value)
    LOOP
        v_position := v_position + 1;
        INSERT INTO public.message_poll_options (message_id, option_text, position)
        VALUES (v_message_id, v_option, v_position)
        RETURNING id INTO v_option_id;
        IF v_position = p_correct_option_position THEN
            UPDATE public.message_polls
            SET correct_option_id = v_option_id
            WHERE message_id = v_message_id;
        END IF;
    END LOOP;
    RETURN v_message_id;
END;
$function$;

REVOKE ALL ON FUNCTION public.create_message_poll_in_topic(uuid, text, jsonb, boolean, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_message_poll_in_topic(uuid, text, jsonb, boolean, uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.create_message_quiz_in_topic(uuid, text, jsonb, smallint, text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.create_message_quiz_in_topic(uuid, text, jsonb, smallint, text, uuid) TO authenticated;
