ALTER TABLE public.message_polls ADD COLUMN IF NOT EXISTS poll_type text NOT NULL DEFAULT 'regular' CHECK(poll_type IN ('regular','quiz'));
ALTER TABLE public.message_polls ADD COLUMN IF NOT EXISTS correct_option_id uuid REFERENCES public.message_poll_options(id) ON DELETE SET NULL;
ALTER TABLE public.message_polls ADD COLUMN IF NOT EXISTS explanation text NOT NULL DEFAULT '' CHECK(char_length(explanation)<=500);
ALTER TABLE public.message_polls ADD COLUMN IF NOT EXISTS hide_results_until_vote boolean NOT NULL DEFAULT false;

CREATE OR REPLACE FUNCTION public.create_message_quiz(p_conversation_id uuid,p_question text,p_options jsonb,p_correct_option_position smallint,p_explanation text DEFAULT '')
RETURNS uuid LANGUAGE plpgsql SECURITY INVOKER SET search_path=''
AS $$
DECLARE v_message uuid; v_option text; v_position smallint:=0; v_option_id uuid;
BEGIN
 IF (SELECT auth.uid()) IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF char_length(btrim(p_question)) NOT BETWEEN 3 AND 300 THEN RAISE EXCEPTION 'Invalid quiz question'; END IF;
 IF p_options IS NULL OR jsonb_typeof(p_options)<>'array' OR jsonb_array_length(p_options) NOT BETWEEN 2 AND 10 THEN RAISE EXCEPTION 'Quiz needs 2 to 10 options'; END IF;
 IF p_correct_option_position<1 OR p_correct_option_position>jsonb_array_length(p_options) THEN RAISE EXCEPTION 'Correct option is invalid'; END IF;
 IF char_length(coalesce(p_explanation,''))>500 THEN RAISE EXCEPTION 'Explanation too long'; END IF;
 IF EXISTS(SELECT 1 FROM jsonb_array_elements_text(p_options) x(value) GROUP BY lower(btrim(value)) HAVING count(*)>1) THEN RAISE EXCEPTION 'Duplicate options'; END IF;
 INSERT INTO public.messages(conversation_id,sender_id,body,message_type) VALUES(p_conversation_id,(SELECT auth.uid()),btrim(p_question),'poll') RETURNING id INTO v_message;
 INSERT INTO public.message_polls(message_id,allow_multiple,poll_type,explanation,hide_results_until_vote) VALUES(v_message,false,'quiz',coalesce(p_explanation,''),true);
 FOR v_option IN SELECT btrim(value) FROM jsonb_array_elements_text(p_options) x(value) LOOP
  v_position:=v_position+1;
  INSERT INTO public.message_poll_options(message_id,option_text,position) VALUES(v_message,v_option,v_position) RETURNING id INTO v_option_id;
  IF v_position=p_correct_option_position THEN UPDATE public.message_polls SET correct_option_id=v_option_id WHERE message_id=v_message; END IF;
 END LOOP;
 RETURN v_message;
END $$;
GRANT EXECUTE ON FUNCTION public.create_message_quiz(uuid,text,jsonb,smallint,text) TO authenticated;
REVOKE ALL ON FUNCTION public.create_message_quiz(uuid,text,jsonb,smallint,text) FROM PUBLIC,anon;
NOTIFY pgrst,'reload schema';