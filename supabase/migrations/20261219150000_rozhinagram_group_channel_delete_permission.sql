-- Allow the owner to delegate permanent group/channel deletion to selected admins.
-- Authorization is checked on the server for every call; UI visibility is not trusted.
CREATE OR REPLACE FUNCTION public.delete_group_channel_for_everyone(p_conversation_id uuid)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := auth.uid();
  v_type text;
  v_avatar_path text;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required';
  END IF;

  SELECT c.conversation_type, c.avatar_path
    INTO v_type, v_avatar_path
  FROM public.conversations c
  WHERE c.id = p_conversation_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Conversation not found';
  END IF;
  IF v_type NOT IN ('group', 'channel') THEN
    RAISE EXCEPTION 'Only groups and channels can be deleted with this operation';
  END IF;
  IF NOT private.has_conversation_permission(p_conversation_id, 'delete_conversation') THEN
    RAISE EXCEPTION 'Only the owner or an administrator with delete permission can delete this group or channel';
  END IF;

  DELETE FROM storage.objects o
  USING public.messages m
  WHERE m.conversation_id = p_conversation_id
    AND m.attachment_path IS NOT NULL
    AND o.bucket_id = 'amz-chat-files'
    AND o.name = m.attachment_path;

  IF v_avatar_path IS NOT NULL THEN
    DELETE FROM storage.objects
    WHERE bucket_id = 'amz-conversation-avatars'
      AND name = v_avatar_path;
  END IF;

  DELETE FROM public.conversations WHERE id = p_conversation_id;
  RETURN TRUE;
END;
$function$;

REVOKE ALL ON FUNCTION public.delete_group_channel_for_everyone(uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.delete_group_channel_for_everyone(uuid) TO authenticated;
