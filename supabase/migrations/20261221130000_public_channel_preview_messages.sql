create or replace function public.get_public_channel_preview(
  p_conversation_id uuid,
  p_limit integer default 20
)
returns setof public.messages
language sql
stable
security definer
set search_path = ''
as $$
  select m.*
  from public.messages m
  join public.conversations c on c.id = m.conversation_id
  where c.id = p_conversation_id
    and c.conversation_type = 'channel'
    and c.is_public is true
    and (m.expires_at is null or m.expires_at > now())
    and m.deleted_at is null
  order by m.created_at desc
  limit greatest(1, least(coalesce(p_limit, 20), 30));
$$;

revoke all on function public.get_public_channel_preview(uuid, integer) from public;
grant execute on function public.get_public_channel_preview(uuid, integer) to authenticated;
