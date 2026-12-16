CREATE OR REPLACE FUNCTION public.set_conversation_invite_approval(p_conversation_id uuid,p_enabled boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_role text;
BEGIN
 SELECT role INTO v_role FROM public.conversation_members WHERE conversation_id=p_conversation_id AND user_id=(SELECT auth.uid());
 IF v_role IS NULL OR v_role NOT IN ('owner','admin') THEN RAISE EXCEPTION 'Administrator permission required'; END IF;
 UPDATE public.conversations SET requires_invite_approval=coalesce(p_enabled,false),updated_at=now() WHERE id=p_conversation_id;
END $$;
GRANT EXECUTE ON FUNCTION public.set_conversation_invite_approval(uuid,boolean) TO authenticated;
REVOKE ALL ON FUNCTION public.set_conversation_invite_approval(uuid,boolean) FROM PUBLIC,anon;
