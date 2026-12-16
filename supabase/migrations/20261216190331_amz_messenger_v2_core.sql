-- AMZ Messenger v2 core schema. Applied as amz_messenger_v2_core.
create table if not exists public.stories (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  body text not null default '',
  media_path text,
  media_mime text,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default (now() + interval '24 hours'),
  constraint stories_content_check check (length(body) <= 500)
);
create index if not exists stories_user_expiry_idx on public.stories(user_id, expires_at desc);
create index if not exists stories_expiry_idx on public.stories(expires_at);

create table if not exists public.story_views (
  story_id uuid not null references public.stories(id) on delete cascade,
  viewer_id uuid not null references auth.users(id) on delete cascade,
  viewed_at timestamptz not null default now(),
  primary key (story_id, viewer_id)
);

create table if not exists public.message_deletions (
  message_id uuid not null references public.messages(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  deleted_at timestamptz not null default now(),
  primary key (message_id, user_id)
);

create table if not exists public.push_devices (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  token text not null,
  platform text not null default 'android',
  device_name text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint push_devices_platform_check check (platform in ('android','ios','web')),
  constraint push_devices_token_unique unique (token)
);
create index if not exists push_devices_user_idx on public.push_devices(user_id);

create index if not exists messages_conversation_created_idx on public.messages(conversation_id, created_at desc);
create index if not exists message_reactions_message_idx on public.message_reactions(message_id);
create index if not exists message_read_receipts_message_idx on public.message_read_receipts(message_id);

alter table public.call_sessions
  add column if not exists recipient_id uuid references auth.users(id) on delete set null,
  add column if not exists ended_at timestamptz;
alter table public.conversations
  add column if not exists slow_mode_seconds integer not null default 0,
  add column if not exists is_verified boolean not null default false;
alter table public.conversation_members
  add column if not exists joined_via_invite boolean not null default false;

alter table public.stories enable row level security;
alter table public.story_views enable row level security;
alter table public.message_deletions enable row level security;
alter table public.push_devices enable row level security;

drop policy if exists "Active stories are visible to signed-in users" on public.stories;
create policy "Active stories are visible to signed-in users" on public.stories
for select to authenticated using (
 expires_at > now() and not exists (
  select 1 from public.user_blocks b
  where (b.blocker_id=(select auth.uid()) and b.blocked_id=stories.user_id)
     or (b.blocker_id=stories.user_id and b.blocked_id=(select auth.uid()))
 )
);
drop policy if exists "Users create their own stories" on public.stories;
create policy "Users create their own stories" on public.stories
for insert to authenticated with check (user_id=(select auth.uid()));
drop policy if exists "Users delete their own stories" on public.stories;
create policy "Users delete their own stories" on public.stories
for delete to authenticated using (user_id=(select auth.uid()));

drop policy if exists "Story owners and viewers can see story views" on public.story_views;
create policy "Story owners and viewers can see story views" on public.story_views
for select to authenticated using (
 viewer_id=(select auth.uid()) or exists (
  select 1 from public.stories s where s.id=story_views.story_id and s.user_id=(select auth.uid())
 )
);
drop policy if exists "Users create their own story views" on public.story_views;
create policy "Users create their own story views" on public.story_views
for insert to authenticated with check (
 viewer_id=(select auth.uid()) and exists (
  select 1 from public.stories s where s.id=story_views.story_id
  and s.expires_at>now() and s.user_id<>(select auth.uid())
 )
);

drop policy if exists "Users read their own message deletions" on public.message_deletions;
create policy "Users read their own message deletions" on public.message_deletions
for select to authenticated using (user_id=(select auth.uid()));
drop policy if exists "Users delete a message for themselves" on public.message_deletions;
create policy "Users delete a message for themselves" on public.message_deletions
for insert to authenticated with check (
 user_id=(select auth.uid()) and exists (
  select 1 from public.messages m where m.id=message_deletions.message_id
  and private.is_conversation_member(m.conversation_id)
 )
);

drop policy if exists "Users manage their own push devices" on public.push_devices;
create policy "Users manage their own push devices" on public.push_devices
for all to authenticated using (user_id=(select auth.uid()))
with check (user_id=(select auth.uid()));

insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values ('amz-avatars','amz-avatars',true,5242880,array['image/jpeg','image/png','image/webp','image/avif'])
on conflict (id) do update set public=true,file_size_limit=5242880,allowed_mime_types=excluded.allowed_mime_types;
insert into storage.buckets(id,name,public,file_size_limit,allowed_mime_types)
values ('amz-stories','amz-stories',false,52428800,array['image/jpeg','image/png','image/webp','image/avif','video/mp4','video/webm','video/quicktime'])
on conflict (id) do update set public=false,file_size_limit=52428800,allowed_mime_types=excluded.allowed_mime_types;
update storage.buckets set file_size_limit=52428800,allowed_mime_types=array[
 'application/pdf','text/plain','text/csv','application/zip','application/x-zip-compressed',
 'application/msword','application/vnd.openxmlformats-officedocument.wordprocessingml.document',
 'application/vnd.ms-excel','application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
 'application/vnd.ms-powerpoint','application/vnd.openxmlformats-officedocument.presentationml.presentation',
 'audio/aac','audio/mpeg','audio/mp4','audio/ogg','audio/webm','audio/wav','audio/x-wav',
 'image/jpeg','image/png','image/webp','image/avif','video/mp4','video/webm','video/quicktime'
] where id='amz-chat-files';

drop policy if exists "Users upload their own avatars" on storage.objects;
create policy "Users upload their own avatars" on storage.objects for insert to authenticated
with check (bucket_id='amz-avatars' and (storage.foldername(name))[1]=(select auth.uid())::text);
drop policy if exists "Users update their own avatars" on storage.objects;
create policy "Users update their own avatars" on storage.objects for update to authenticated
using (bucket_id='amz-avatars' and (storage.foldername(name))[1]=(select auth.uid())::text)
with check (bucket_id='amz-avatars' and (storage.foldername(name))[1]=(select auth.uid())::text);
drop policy if exists "Users delete their own avatars" on storage.objects;
create policy "Users delete their own avatars" on storage.objects for delete to authenticated
using (bucket_id='amz-avatars' and (storage.foldername(name))[1]=(select auth.uid())::text);
drop policy if exists "Anyone can view public avatars" on storage.objects;
create policy "Anyone can view public avatars" on storage.objects for select to public using (bucket_id='amz-avatars');

drop policy if exists "Users upload their own stories" on storage.objects;
create policy "Users upload their own stories" on storage.objects for insert to authenticated
with check (bucket_id='amz-stories' and (storage.foldername(name))[1]=(select auth.uid())::text);
drop policy if exists "Story owners can delete their own media" on storage.objects;
create policy "Story owners can delete their own media" on storage.objects for delete to authenticated
using (bucket_id='amz-stories' and (storage.foldername(name))[1]=(select auth.uid())::text);
drop policy if exists "Users can read active story media" on storage.objects;
create policy "Users can read active story media" on storage.objects for select to authenticated using (
 bucket_id='amz-stories' and exists (
  select 1 from public.stories s where s.media_path=storage.objects.name and s.expires_at>now()
  and not exists (
   select 1 from public.user_blocks b where
   (b.blocker_id=(select auth.uid()) and b.blocked_id=s.user_id)
   or (b.blocker_id=s.user_id and b.blocked_id=(select auth.uid()))
  )
 )
);

create or replace function public.toggle_message_pin(p_message_id uuid,p_pinned boolean)
returns void language plpgsql security definer set search_path=''
as $function$
declare target_conversation uuid; target_type text; member_role text;
begin
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 select m.conversation_id,c.conversation_type,cm.role into target_conversation,target_type,member_role
 from public.messages m join public.conversations c on c.id=m.conversation_id
 join public.conversation_members cm on cm.conversation_id=c.id and cm.user_id=auth.uid()
 where m.id=p_message_id;
 if target_conversation is null then raise exception 'Message not found'; end if;
 if target_type in ('group','channel') and member_role not in ('owner','admin') then raise exception 'Only group administrators can pin messages'; end if;
 update public.messages set is_pinned=coalesce(p_pinned,false) where id=p_message_id;
end;
$function$;

create or replace function public.delete_message_for_me(p_message_id uuid)
returns void language plpgsql security definer set search_path=''
as $function$
begin
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 if not exists(select 1 from public.messages m where m.id=p_message_id and private.is_conversation_member(m.conversation_id)) then
  raise exception 'Message not found';
 end if;
 insert into public.message_deletions(message_id,user_id) values(p_message_id,auth.uid())
 on conflict(message_id,user_id) do update set deleted_at=now();
end;
$function$;

create or replace function public.manage_conversation_member(
 p_conversation_id uuid,p_user_id uuid,p_action text,p_role text default 'member'
) returns void language plpgsql security definer set search_path=''
as $function$
declare actor_role text; owner_id uuid;
begin
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 select role into actor_role from public.conversation_members where conversation_id=p_conversation_id and user_id=auth.uid();
 select created_by into owner_id from public.conversations where id=p_conversation_id;
 if actor_role is null then raise exception 'Not a conversation member'; end if;
 if p_action='leave' and p_user_id=auth.uid() then
  if actor_role='owner' then raise exception 'Transfer ownership before leaving'; end if;
  delete from public.conversation_members where conversation_id=p_conversation_id and user_id=auth.uid();
  return;
 end if;
 if actor_role not in ('owner','admin') then raise exception 'Administrator permission required'; end if;
 if p_user_id=owner_id then raise exception 'The owner cannot be removed or demoted'; end if;
 if p_action='remove' then
  delete from public.conversation_members where conversation_id=p_conversation_id and user_id=p_user_id;
 elsif p_action='promote' then
  if actor_role<>'owner' or p_role not in ('admin','member') then raise exception 'Only the owner can change admin roles'; end if;
  update public.conversation_members set role=p_role where conversation_id=p_conversation_id and user_id=p_user_id;
 else raise exception 'Unsupported member action';
 end if;
end;
$function$;

create or replace function public.create_conversation(p_member_ids uuid[],p_is_group boolean default false,p_title text default null)
returns uuid language plpgsql security definer set search_path=''
as $function$
declare new_conversation_id uuid; peer_id uuid;
begin
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 if p_member_ids is null then p_member_ids:=array[]::uuid[]; end if;
 if cardinality(p_member_ids)>99 then raise exception 'Too many members'; end if;
 if coalesce(p_is_group,false) then
  if p_title is null or length(trim(p_title))<2 or length(trim(p_title))>80 then raise exception 'Group title must be 2-80 characters'; end if;
 else
  if cardinality(p_member_ids)<>1 then raise exception 'Direct chats require exactly one other user'; end if;
  peer_id:=p_member_ids[1];
  if peer_id=auth.uid() then raise exception 'Cannot create direct chat with yourself'; end if;
  if not exists(select 1 from public.profiles where id=peer_id) then raise exception 'User not found'; end if;
  if exists(select 1 from public.user_blocks b where (b.blocker_id=auth.uid() and b.blocked_id=peer_id) or (b.blocker_id=peer_id and b.blocked_id=auth.uid())) then raise exception 'This user is unavailable'; end if;
  select c.id into new_conversation_id from public.conversations c
  where c.conversation_type='direct'
   and exists(select 1 from public.conversation_members cm where cm.conversation_id=c.id and cm.user_id=auth.uid())
   and exists(select 1 from public.conversation_members cm where cm.conversation_id=c.id and cm.user_id=peer_id)
   and (select count(*) from public.conversation_members cm where cm.conversation_id=c.id)=2
  limit 1;
  if new_conversation_id is not null then return new_conversation_id; end if;
 end if;
 insert into public.conversations(title,is_group,created_by,conversation_type)
 values(case when p_is_group then trim(p_title) else null end,coalesce(p_is_group,false),auth.uid(),case when p_is_group then 'group' else 'direct' end)
 returning id into new_conversation_id;
 insert into public.conversation_members(conversation_id,user_id,role) values(new_conversation_id,auth.uid(),'owner');
 if cardinality(p_member_ids)>0 then
  insert into public.conversation_members(conversation_id,user_id,role)
  select new_conversation_id,u,'member' from unnest(p_member_ids) u
  where u<>auth.uid() and exists(select 1 from public.profiles p where p.id=u)
  on conflict do nothing;
 end if;
 return new_conversation_id;
end;
$function$;

drop policy if exists "Members can update calls" on public.call_sessions;
drop policy if exists "Call participants can update their calls" on public.call_sessions;
create policy "Call participants can update their calls" on public.call_sessions
for update to authenticated using ((select auth.uid())=initiator_id or (select auth.uid())=recipient_id)
with check ((select auth.uid())=initiator_id or (select auth.uid())=recipient_id);

grant select,insert,delete on public.stories to authenticated;
grant select,insert on public.story_views to authenticated;
grant select,insert on public.message_deletions to authenticated;
grant select,insert,update,delete on public.push_devices to authenticated;
grant execute on function public.toggle_message_pin(uuid,boolean) to authenticated;
grant execute on function public.delete_message_for_me(uuid) to authenticated;
grant execute on function public.manage_conversation_member(uuid,uuid,text,text) to authenticated;
grant execute on function public.create_conversation(uuid[],boolean,text) to authenticated;
grant execute on function public.join_conversation_by_invite(text) to authenticated;
grant execute on function public.create_conversation_invite(uuid,integer,integer) to authenticated;
grant execute on function public.create_channel(text,text,boolean) to authenticated;
revoke all on function public.toggle_message_pin(uuid,boolean) from public,anon;
revoke all on function public.delete_message_for_me(uuid) from public,anon;
revoke all on function public.manage_conversation_member(uuid,uuid,text,text) from public,anon;
revoke all on function public.create_conversation(uuid[],boolean,text) from public,anon;
revoke all on function public.join_conversation_by_invite(text) from public,anon;
revoke all on function public.create_conversation_invite(uuid,integer,integer) from public,anon;
revoke all on function public.create_channel(text,text,boolean) from public,anon;
