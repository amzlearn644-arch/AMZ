create or replace function public.delete_message_for_everyone(p_message_id uuid)
returns boolean
language plpgsql
security definer
set search_path to ''
as $function$
declare
  v_uid uuid := (select auth.uid());
  v_conversation uuid;
  v_sender uuid;
  v_type text;
  v_role text;
  v_attachment text;
  v_changed integer;
begin
  if v_uid is null then raise exception 'Authentication required'; end if;

  select m.conversation_id,m.sender_id,c.conversation_type,cm.role,m.attachment_path
    into v_conversation,v_sender,v_type,v_role,v_attachment
  from public.messages m
  join public.conversations c on c.id=m.conversation_id
  join public.conversation_members cm on cm.conversation_id=c.id and cm.user_id=v_uid
  where m.id=p_message_id
  for update of m;

  if v_conversation is null then return false; end if;

  if v_sender <> v_uid then
    if v_type='direct' then
      null;
    elsif v_type='group' and private.has_conversation_permission(v_conversation,'manage_messages') then
      null;
    elsif v_type='channel' and v_role='owner'
      and exists (select 1 from public.conversations c where c.id=v_conversation and c.created_by=v_uid) then
      null;
    else
      return false;
    end if;
  end if;

  if v_attachment is not null then
    begin
      delete from storage.objects
      where bucket_id='amz-chat-files' and name=v_attachment;
    exception when others then
      raise warning 'Attachment cleanup failed for message %: %', p_message_id, SQLERRM;
    end;
  end if;

  delete from public.messages where id=p_message_id;
  get diagnostics v_changed = row_count;
  return v_changed = 1;
end;
$function$;
