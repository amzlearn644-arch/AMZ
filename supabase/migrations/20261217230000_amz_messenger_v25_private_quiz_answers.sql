DROP FUNCTION IF EXISTS public.get_message_poll_state(uuid);
CREATE FUNCTION public.get_message_poll_state(p_message_id uuid)
RETURNS TABLE(
 allow_multiple boolean,is_closed boolean,option_id uuid,option_text text,vote_count bigint,my_vote boolean,
 poll_type text,correct_option_id uuid,explanation text,hide_results_until_vote boolean
)
LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_has_voted boolean;
BEGIN
 IF v_uid IS NULL OR NOT EXISTS(
  SELECT 1 FROM public.messages m JOIN public.conversation_members cm ON cm.conversation_id=m.conversation_id
  WHERE m.id=p_message_id AND cm.user_id=v_uid AND (m.expires_at IS NULL OR m.expires_at>now())
 ) THEN RAISE EXCEPTION 'به این نظرسنجی دسترسی نداری.'; END IF;
 SELECT EXISTS(SELECT 1 FROM public.message_poll_votes v WHERE v.message_id=p_message_id AND v.user_id=v_uid) INTO v_has_voted;
 RETURN QUERY
 SELECT p.allow_multiple,p.is_closed,o.id,o.option_text,
  CASE WHEN p.hide_results_until_vote AND NOT v_has_voted THEN 0 ELSE count(v.option_id)::bigint END,
  coalesce(bool_or(v.user_id=v_uid),false),p.poll_type,
  CASE WHEN p.poll_type='quiz' AND v_has_voted THEN p.correct_option_id ELSE NULL END,
  CASE WHEN p.poll_type='quiz' AND v_has_voted THEN p.explanation ELSE '' END,
  p.hide_results_until_vote
 FROM public.message_polls p
 JOIN public.message_poll_options o ON o.message_id=p.message_id
 LEFT JOIN public.message_poll_votes v ON v.message_id=p.message_id AND v.option_id=o.id
 WHERE p.message_id=p_message_id
 GROUP BY p.allow_multiple,p.is_closed,o.id,o.option_text,o.position,p.poll_type,p.correct_option_id,p.explanation,p.hide_results_until_vote
 ORDER BY o.position;
END $$;
GRANT EXECUTE ON FUNCTION public.get_message_poll_state(uuid) TO authenticated;
REVOKE ALL ON FUNCTION public.get_message_poll_state(uuid) FROM PUBLIC,anon;
REVOKE SELECT ON public.message_polls FROM authenticated;
GRANT SELECT(message_id,allow_multiple,is_closed,created_at,poll_type,explanation,hide_results_until_vote)
 ON public.message_polls TO authenticated;
