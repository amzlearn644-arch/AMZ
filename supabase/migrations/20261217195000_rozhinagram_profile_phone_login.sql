drop function if exists public.get_profile_view(uuid);

create function public.get_profile_view(p_user_id uuid)
returns table(
  id uuid,
  username text,
  display_name text,
  avatar_url text,
  bio text,
  last_seen_at timestamptz,
  last_seen_visibility text,
  profile_photo_visibility text,
  typing_visibility text,
  read_receipts_enabled boolean,
  public_key text,
  phone_number text
)
language sql
stable
security definer
set search_path = ''
as $function$
  select
    p.id,
    p.username,
    p.display_name,
    p.avatar_url,
    p.bio,
    case
      when p.id = (select auth.uid())
        or p.last_seen_visibility = 'everyone'
        or (
          p.last_seen_visibility = 'contacts'
          and exists (
            select 1
            from public.conversation_members viewer
            join public.conversation_members owner
              on owner.conversation_id = viewer.conversation_id
            join public.conversations c
              on c.id = viewer.conversation_id
            where viewer.user_id = (select auth.uid())
              and owner.user_id = p.id
              and c.conversation_type = 'direct'
          )
        )
      then p.last_seen_at
      else null
    end,
    p.last_seen_visibility,
    p.profile_photo_visibility,
    p.typing_visibility,
    p.read_receipts_enabled,
    p.public_key,
    case when p.id = (select auth.uid()) then p.phone_number else null end
  from public.profiles p
  where p.id = p_user_id and (select auth.uid()) is not null;
$function$;

revoke all on function public.get_profile_view(uuid) from public, anon;
grant execute on function public.get_profile_view(uuid) to authenticated;
