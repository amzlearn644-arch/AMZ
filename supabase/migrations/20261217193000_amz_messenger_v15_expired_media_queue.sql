CREATE OR REPLACE FUNCTION private.queue_expired_message_media()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 IF OLD.attachment_path IS NOT NULL THEN
  INSERT INTO public.expired_media_cleanup_queue(bucket_id,object_path)
  VALUES('amz-chat-files',OLD.attachment_path) ON CONFLICT(bucket_id,object_path) DO NOTHING;
 END IF;
 RETURN OLD;
END $$;
REVOKE ALL ON FUNCTION private.queue_expired_message_media() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS queue_expired_message_media ON public.messages;
CREATE TRIGGER queue_expired_message_media AFTER DELETE ON public.messages
 FOR EACH ROW EXECUTE FUNCTION private.queue_expired_message_media();

CREATE OR REPLACE FUNCTION private.purge_expired_messages()
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 DELETE FROM public.messages WHERE expires_at IS NOT NULL AND expires_at<=now();
END $$;
REVOKE ALL ON FUNCTION private.purge_expired_messages() FROM PUBLIC,anon,authenticated;
SELECT cron.schedule('amz-purge-expired-messages','*/10 * * * *','SELECT private.purge_expired_messages()');
