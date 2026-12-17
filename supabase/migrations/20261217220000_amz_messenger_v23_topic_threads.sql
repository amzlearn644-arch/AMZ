ALTER TABLE public.messages ADD COLUMN IF NOT EXISTS topic_id uuid REFERENCES public.conversation_topics(id) ON DELETE SET NULL;
ALTER TABLE public.scheduled_messages ADD COLUMN IF NOT EXISTS topic_id uuid REFERENCES public.conversation_topics(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS messages_conversation_topic_created_idx ON public.messages(conversation_id,topic_id,created_at DESC);

CREATE OR REPLACE FUNCTION private.validate_message_topic()
RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_conversation uuid; v_closed boolean;
BEGIN
 IF NEW.topic_id IS NULL THEN RETURN NEW; END IF;
 SELECT conversation_id,is_closed INTO v_conversation,v_closed FROM public.conversation_topics WHERE id=NEW.topic_id;
 IF v_conversation IS NULL OR v_conversation<>NEW.conversation_id OR v_closed THEN
  RAISE EXCEPTION 'Topic is unavailable for this conversation';
 END IF;
 RETURN NEW;
END $$;
REVOKE ALL ON FUNCTION private.validate_message_topic() FROM PUBLIC,anon,authenticated;
DROP TRIGGER IF EXISTS validate_message_topic ON public.messages;
CREATE TRIGGER validate_message_topic BEFORE INSERT OR UPDATE OF topic_id ON public.messages
 FOR EACH ROW EXECUTE FUNCTION private.validate_message_topic();
