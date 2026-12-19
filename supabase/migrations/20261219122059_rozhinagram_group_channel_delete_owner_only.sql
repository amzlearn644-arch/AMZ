-- Delete a group or channel for all members. Only its owner may do this.
-- Conversation deletion cascades through members, messages and related metadata.
create or replace function public.delete_group_channel_for_everyone(p_conversation_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_uid uuid := auth.uid();
  v_type text;
  v_role text;
  v_avatar_path text;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  select c.conversation_type, cm.role, c.avatar_path
    into v_type, v_role, v_avatar_path
  from public.conversations c
  join public.conversation_members cm
    on cm.conversation_id = c.id and cm.user_id = v_uid
  where c.id = p_conversation_id
  for update of c;

  if not found then
    raise exception 'Conversation not found';
  end if;
  if v_type not in ('group', 'channel') then
    raise exception 'Only groups and channels can be deleted with this operation';
  end if;
  if v_role <> 'owner' then
    raise exception 'Only the conversation owner can delete this group or channel';
  end if;

  delete from storage.objects o
  using public.messages m
  where m.conversation_id = p_conversation_id
    and m.attachment_path is not null
    and o.bucket_id = 'amz-chat-files'
    and o.name = m.attachment_path;

  if v_avatar_path is not null then
    delete from storage.objects
    where bucket_id = 'amz-conversation-avatars'
      and name = v_avatar_path;
  end if;

  delete from public.conversations where id = p_conversation_id;
  return true;
end;
$function$;

revoke all on function public.delete_group_channel_for_everyone(uuid) from public;
grant execute on function public.delete_group_channel_for_everyone(uuid) to authenticated;
