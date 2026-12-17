create table if not exists public.profile_photos (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  storage_path text not null unique,
  position integer not null default 0 check (position between 0 and 5),
  created_at timestamptz not null default now(),
  constraint profile_photos_user_position_unique unique (user_id, position)
);

create index if not exists profile_photos_user_order_idx
  on public.profile_photos(user_id, position, created_at);

alter table public.profile_photos enable row level security;

drop policy if exists "Users view permitted profile photos" on public.profile_photos;
create policy "Users view permitted profile photos"
on public.profile_photos for select to authenticated
using (
  user_id = (select auth.uid())
  or exists (
    select 1
    from public.profiles p
    where p.id = profile_photos.user_id
      and (
        p.profile_photo_visibility = 'everyone'
        or (
          p.profile_photo_visibility = 'contacts'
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
      )
  )
);

drop policy if exists "Users add their own profile photos" on public.profile_photos;
create policy "Users add their own profile photos"
on public.profile_photos for insert to authenticated
with check (user_id = (select auth.uid()));

drop policy if exists "Users update their own profile photos" on public.profile_photos;
create policy "Users update their own profile photos"
on public.profile_photos for update to authenticated
using (user_id = (select auth.uid()))
with check (user_id = (select auth.uid()));

drop policy if exists "Users delete their own profile photos" on public.profile_photos;
create policy "Users delete their own profile photos"
on public.profile_photos for delete to authenticated
using (user_id = (select auth.uid()));

grant select, insert, update, delete on public.profile_photos to authenticated;
