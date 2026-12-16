CREATE OR REPLACE FUNCTION private.enforce_message_send_limits()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_slow integer; v_last timestamptz; v_count integer; v_type text;
BEGIN
 IF v_uid IS NULL THEN RETURN NEW; END IF;
 IF NEW.sender_id<>v_uid THEN RAISE EXCEPTION 'Sender identity mismatch'; END IF;
 PERFORM pg_catalog.pg_advisory_xact_lock(pg_catalog.hashtextextended(NEW.conversation_id::text||':'||v_uid::text,0));
 SELECT c.slow_mode_seconds,c.conversation_type INTO v_slow,v_type FROM public.conversations c WHERE c.id=NEW.conversation_id;
 IF v_type='direct' AND EXISTS(SELECT 1 FROM public.conversation_members peer JOIN public.user_blocks b ON
  (b.blocker_id=v_uid AND b.blocked_id=peer.user_id) OR (b.blocker_id=peer.user_id AND b.blocked_id=v_uid)
  WHERE peer.conversation_id=NEW.conversation_id AND peer.user_id<>v_uid) THEN
  RAISE EXCEPTION 'ارسال پیام به این کاربر امکان‌پذیر نیست.';
 END IF;
 SELECT max(m.created_at) INTO v_last FROM public.messages m WHERE m.conversation_id=NEW.conversation_id AND m.sender_id=v_uid;
 IF coalesce(v_slow,0)>0 AND v_last IS NOT NULL AND v_last>now()-make_interval(secs=>v_slow) THEN
  RAISE EXCEPTION 'محدودیت ارسال فعال است؛ کمی صبر کن.';
 END IF;
 SELECT count(*) INTO v_count FROM public.messages m WHERE m.sender_id=v_uid AND m.created_at>now()-interval '1 minute';
 IF v_count>=30 THEN RAISE EXCEPTION 'تعداد پیام‌های ارسالی در دقیقه بیش از حد مجاز است.'; END IF;
 RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION private.enforce_message_send_limits() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS enforce_message_send_limits ON public.messages;
CREATE TRIGGER enforce_message_send_limits BEFORE INSERT ON public.messages
 FOR EACH ROW EXECUTE FUNCTION private.enforce_message_send_limits();

CREATE OR REPLACE FUNCTION private.enforce_report_rate_limit()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_count integer;
BEGIN
 IF NEW.reporter_id<>(SELECT auth.uid()) THEN RAISE EXCEPTION 'Reporter identity mismatch'; END IF;
 SELECT count(*) INTO v_count FROM public.user_reports r
 WHERE r.reporter_id=NEW.reporter_id AND r.created_at>now()-interval '1 hour';
 IF v_count>=5 THEN RAISE EXCEPTION 'حداکثر ۵ گزارش در ساعت مجاز است.'; END IF;
 RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION private.enforce_report_rate_limit() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS enforce_report_rate_limit ON public.user_reports;
CREATE TRIGGER enforce_report_rate_limit BEFORE INSERT ON public.user_reports
 FOR EACH ROW EXECUTE FUNCTION private.enforce_report_rate_limit();
