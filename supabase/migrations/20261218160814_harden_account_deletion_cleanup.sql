create or replace function public.account_deletion_storage_objects(p_user_id uuid)
returns table(bucket_id text, object_path text)
language plpgsql
security definer
set search_path = ''
as $$
begin
  if coalesce(auth.jwt() ->> 'role', '') <> 'service_role' then
    raise exception 'Service role required';
  end if;
  return query
    select o.bucket_id::text, o.name::text from storage.objects o where o.owner_id = p_user_id::text
    union
    select 'amz-avatars'::text, p.storage_path::text from public.profile_photos p where p.user_id = p_user_id and p.storage_path is not null
    union
    select 'amz-stories'::text, s.media_path::text from public.stories s where s.user_id = p_user_id and s.media_path is not null
    union
    select 'amz-saved-notes'::text, n.attachment_path::text from public.saved_notes n where n.user_id = p_user_id and n.attachment_path is not null
    union
    select 'amz-chat-files'::text, m.attachment_path::text from public.messages m where m.sender_id = p_user_id and m.attachment_path is not null;
end;
$$;
revoke all on function public.account_deletion_storage_objects(uuid) from public, anon, authenticated;
grant execute on function public.account_deletion_storage_objects(uuid) to service_role;

create or replace function public.delete_account_data(p_user_id uuid)
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_conversation_id uuid;
  v_replacement_user uuid;
  v_was_owner boolean;
begin
  if coalesce(auth.jwt() ->> 'role', '') <> 'service_role' then
    raise exception 'Service role required';
  end if;
  for v_conversation_id in
    select cm.conversation_id from public.conversation_members cm where cm.user_id = p_user_id
    union
    select c.id from public.conversations c where c.created_by = p_user_id
  loop
    select cm.user_id into v_replacement_user
    from public.conversation_members cm
    where cm.conversation_id = v_conversation_id and cm.user_id <> p_user_id
    order by case cm.role when 'owner' then 0 when 'admin' then 1 else 2 end, cm.joined_at
    limit 1;
    select exists (
      select 1 from public.conversation_members cm
      where cm.conversation_id = v_conversation_id and cm.user_id = p_user_id and cm.role = 'owner'
    ) or exists (
      select 1 from public.conversations c where c.id = v_conversation_id and c.created_by = p_user_id
    ) into v_was_owner;
    if v_replacement_user is null then
      delete from public.conversations where id = v_conversation_id;
    else
      update public.conversations set created_by = case when created_by = p_user_id then v_replacement_user else created_by end where id = v_conversation_id;
      update public.conversation_topics set created_by = v_replacement_user where conversation_id = v_conversation_id and created_by = p_user_id;
      if v_was_owner then
        update public.conversation_members set role = 'owner' where conversation_id = v_conversation_id and user_id = v_replacement_user;
      end if;
      delete from public.conversation_members where conversation_id = v_conversation_id and user_id = p_user_id;
    end if;
  end loop;
  update public.stories set allowed_user_ids = array_remove(allowed_user_ids, p_user_id) where p_user_id = any(allowed_user_ids);
  delete from public.call_sessions where initiator_id = p_user_id or recipient_id = p_user_id;
  delete from public.chat_typing_status where user_id = p_user_id;
  delete from public.conversation_admin_audit where actor_id = p_user_id or target_user_id = p_user_id;
  delete from public.conversation_join_requests where user_id = p_user_id or reviewed_by = p_user_id;
  delete from public.device_registrations where user_id = p_user_id;
  delete from public.message_deletions where user_id = p_user_id;
  delete from public.message_delivery_receipts where user_id = p_user_id;
  delete from public.message_edit_history where editor_id = p_user_id;
  delete from public.message_envelopes where sender_id = p_user_id or recipient_id = p_user_id;
  delete from public.message_poll_votes where user_id = p_user_id;
  delete from public.message_reactions where user_id = p_user_id;
  delete from public.message_read_receipts where user_id = p_user_id;
  delete from public.profile_photos where user_id = p_user_id;
  delete from public.push_devices where user_id = p_user_id;
  delete from public.push_notification_preferences where user_id = p_user_id;
  delete from public.saved_messages where user_id = p_user_id;
  delete from public.saved_notes where user_id = p_user_id;
  delete from public.scheduled_messages where sender_id = p_user_id;
  delete from public.stories where user_id = p_user_id;
  delete from public.story_close_friends where owner_id = p_user_id or friend_id = p_user_id;
  delete from public.story_replies where sender_id = p_user_id;
  delete from public.story_views where viewer_id = p_user_id;
  delete from public.user_chat_folders where user_id = p_user_id;
  delete from public.user_blocks where blocker_id = p_user_id or blocked_id = p_user_id;
  delete from public.user_reports where reporter_id = p_user_id;
  delete from public.conversation_members where user_id = p_user_id;
  delete from public.profiles where id = p_user_id;
end;
$$;
revoke all on function public.delete_account_data(uuid) from public, anon, authenticated;
grant execute on function public.delete_account_data(uuid) to service_role;
