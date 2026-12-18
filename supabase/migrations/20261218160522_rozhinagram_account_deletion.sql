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
    select o.bucket_id::text, o.name::text
    from storage.objects o
    where o.owner_id = p_user_id::text
    group by o.bucket_id, o.name;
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
begin
  if coalesce(auth.jwt() ->> 'role', '') <> 'service_role' then
    raise exception 'Service role required';
  end if;

  -- Preserve shared conversation history; delete conversations with no remaining members.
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

    if v_replacement_user is null then
      delete from public.conversations where id = v_conversation_id;
    else
      update public.conversations
      set created_by = case when created_by = p_user_id then v_replacement_user else created_by end
      where id = v_conversation_id;
      update public.conversation_topics
      set created_by = v_replacement_user
      where conversation_id = v_conversation_id and created_by = p_user_id;
      delete from public.conversation_members
      where conversation_id = v_conversation_id and user_id = p_user_id;
    end if;
  end loop;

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
