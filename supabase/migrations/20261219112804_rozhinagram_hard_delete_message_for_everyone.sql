-- Permanently remove a message for everyone, without leaving a tombstone.
-- Only the original sender may invoke this action; FK cascades clean up receipts,
-- reactions, edit history and saved-message references.
create or replace function public.delete_message_for_everyone(p_message_id uuid)
returns boolean
language plpgsql
security definer
set search_path = ''
as $$
declare
    v_deleted integer;
begin
    if auth.uid() is null then
        raise exception 'Authentication required';
    end if;

    delete from public.messages m
    where m.id = p_message_id
      and m.sender_id = auth.uid()
      and exists (
          select 1
          from public.conversation_members cm
          where cm.conversation_id = m.conversation_id
            and cm.user_id = auth.uid()
      );

    get diagnostics v_deleted = row_count;
    return v_deleted = 1;
end;
$$;

revoke all on function public.delete_message_for_everyone(uuid) from public, anon;
grant execute on function public.delete_message_for_everyone(uuid) to authenticated;
