-- Allow each signed-in user to read their own membership row, including archived
-- memberships, so public-channel joins can safely restore an existing membership.
create policy "Users can view their own conversation memberships"
on public.conversation_members
for select
to authenticated
using (user_id = (select auth.uid()));

-- Idempotent public-channel join: insert a new membership or unarchive an old one.
create or replace function public.join_public_channel(p_conversation_id uuid)
returns boolean
language plpgsql
security invoker
set search_path = public
as $$
declare
  current_user_id uuid := auth.uid();
begin
  if current_user_id is null then
    raise exception 'برای پیوستن باید وارد حساب شوی.';
  end if;

  if not exists (
    select 1
    from public.conversations c
    where c.id = p_conversation_id
      and c.conversation_type = 'channel'
      and c.is_public = true
  ) then
    raise exception 'این کانال عمومی نیست یا دیگر وجود ندارد.';
  end if;

  insert into public.conversation_members (
    conversation_id, user_id, role, is_archived, joined_via_invite
  )
  values (p_conversation_id, current_user_id, 'member', false, false)
  on conflict (conversation_id, user_id)
  do update set is_archived = false;

  return true;
end;
$$;

revoke all on function public.join_public_channel(uuid) from public, anon;
grant execute on function public.join_public_channel(uuid) to authenticated;
