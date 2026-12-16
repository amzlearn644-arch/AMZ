ALTER TABLE public.messages ADD COLUMN IF NOT EXISTS is_silent boolean NOT NULL DEFAULT false;
ALTER TABLE public.scheduled_messages ADD COLUMN IF NOT EXISTS send_when_online boolean NOT NULL DEFAULT false;

CREATE OR REPLACE FUNCTION public.schedule_message_when_online(
 p_id uuid,p_conversation_id uuid,p_body text,p_reply_to uuid DEFAULT NULL,p_expires_in_seconds bigint DEFAULT NULL
) RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_type text;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF char_length(btrim(p_body)) NOT BETWEEN 1 AND 10000 THEN RAISE EXCEPTION 'Invalid message body'; END IF;
 SELECT conversation_type INTO v_type FROM public.conversations WHERE id=p_conversation_id;
 IF v_type<>'direct' THEN RAISE EXCEPTION 'Send-when-online is only supported in direct chats'; END IF;
 IF NOT EXISTS(SELECT 1 FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=v_uid) THEN RAISE EXCEPTION 'Not a conversation member'; END IF;
 INSERT INTO public.scheduled_messages(id,conversation_id,sender_id,body,reply_to,expires_in_seconds,send_at,send_when_online)
 VALUES(p_id,p_conversation_id,v_uid,btrim(p_body),p_reply_to,p_expires_in_seconds,now()+interval '30 days',true);
 RETURN p_id;
END $$;
GRANT EXECUTE ON FUNCTION public.schedule_message_when_online(uuid,uuid,text,uuid,bigint) TO authenticated;
REVOKE ALL ON FUNCTION public.schedule_message_when_online(uuid,uuid,text,uuid,bigint) FROM PUBLIC,anon;

CREATE OR REPLACE FUNCTION public.dispatch_scheduled_messages()
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_row public.scheduled_messages%ROWTYPE; v_count integer:=0;
BEGIN
 FOR v_row IN
  SELECT sm.* FROM public.scheduled_messages sm
  WHERE sm.sent_at IS NULL AND sm.cancelled_at IS NULL
   AND (sm.send_at<=now() OR (sm.send_when_online=true AND EXISTS(
    SELECT 1 FROM public.conversation_members peer
    JOIN public.profiles p ON p.id=peer.user_id
    WHERE peer.conversation_id=sm.conversation_id AND peer.user_id<>sm.sender_id
     AND p.last_seen_at>now()-interval '90 seconds')))
  ORDER BY sm.send_at FOR UPDATE SKIP LOCKED LIMIT 200
 LOOP
  INSERT INTO public.messages(id,conversation_id,sender_id,body,reply_to,expires_at)
  VALUES(v_row.id,v_row.conversation_id,v_row.sender_id,v_row.body,v_row.reply_to,
   CASE WHEN v_row.expires_in_seconds IS NULL THEN NULL ELSE now()+make_interval(secs=>v_row.expires_in_seconds::double precision) END)
  ON CONFLICT(id) DO NOTHING;
  UPDATE public.scheduled_messages SET sent_at=now(),send_when_online=false WHERE id=v_row.id AND sent_at IS NULL;
  v_count:=v_count+1;
 END LOOP;
 RETURN v_count;
END $$;
REVOKE ALL ON FUNCTION public.dispatch_scheduled_messages() FROM PUBLIC,anon,authenticated;
