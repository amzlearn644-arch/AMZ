-- Extend message payload types and fix invite use counting.
alter table public.messages drop constraint if exists messages_message_type_check;
alter table public.messages add constraint messages_message_type_check
  check (message_type = any (array['text','file','voice','system','image','video']));

create or replace function public.join_conversation_by_invite(p_invite_code text)
returns uuid language plpgsql security definer set search_path=''
as $function$
declare target_id uuid; owner_id uuid; max_uses integer; used_count integer; expiry timestamptz;
begin
 if auth.uid() is null then raise exception 'Authentication required'; end if;
 select c.id,c.created_by,c.invite_max_uses,c.invite_uses,c.invite_expires_at
 into target_id,owner_id,max_uses,used_count,expiry
 from public.conversations c where c.invite_code=p_invite_code for update;
 if target_id is null then raise exception 'Invite link is invalid'; end if;
 if expiry is not null and expiry<=now() then raise exception 'Invite link expired'; end if;
 if max_uses is not null and used_count>=max_uses then raise exception 'Invite link limit reached'; end if;
 if exists(select 1 from public.user_blocks b where
  (b.blocker_id=auth.uid() and b.blocked_id=owner_id) or (b.blocker_id=owner_id and b.blocked_id=auth.uid())) then
  raise exception 'You cannot join this conversation';
 end if;
 insert into public.conversation_members(conversation_id,user_id,role,joined_via_invite)
 values(target_id,auth.uid(),'member',true) on conflict do nothing;
 if found then update public.conversations set invite_uses=invite_uses+1 where id=target_id; end if;
 return target_id;
end;
$function$;
revoke all on function public.join_conversation_by_invite(text) from public,anon;
grant execute on function public.join_conversation_by_invite(text) to authenticated;
