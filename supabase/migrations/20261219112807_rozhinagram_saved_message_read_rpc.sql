-- Read saved message rows through one authenticated query. This avoids silently
-- dropping saved rows when the per-message SELECT is blocked by message RLS.
create or replace function public.get_my_saved_messages()
returns setof public.messages
language sql
stable
security definer
set search_path = ''
as $$
    select m.*
    from public.saved_messages sm
    join public.messages m on m.id = sm.message_id
    where sm.user_id = auth.uid()
    order by sm.saved_at desc
    limit 100;
$$;

revoke all on function public.get_my_saved_messages() from public, anon;
grant execute on function public.get_my_saved_messages() to authenticated;
