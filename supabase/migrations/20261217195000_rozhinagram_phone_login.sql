alter table public.profiles
  add column if not exists phone_number text;

alter table public.profiles
  drop constraint if exists profiles_phone_number_format_check;

alter table public.profiles
  add constraint profiles_phone_number_format_check
  check (phone_number is null or phone_number ~ '^09[0-9]{9}$');

create unique index if not exists profiles_phone_number_unique
  on public.profiles(phone_number)
  where phone_number is not null;

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  candidate text;
  candidate_phone text;
begin
  candidate := coalesce(
    nullif(new.raw_user_meta_data ->> 'username', ''),
    'user_' || substr(replace(new.id::text, '-', ''), 1, 12)
  );
  candidate_phone := nullif(new.raw_user_meta_data ->> 'phone_number', '');
  if candidate_phone is not null and candidate_phone !~ '^09[0-9]{9}$' then
    raise exception 'Phone number must be 11 digits and start with 09';
  end if;
  insert into public.profiles (id, username, display_name, phone_number)
  values (
    new.id,
    candidate,
    coalesce(nullif(new.raw_user_meta_data ->> 'display_name', ''), 'کاربر جدید'),
    candidate_phone
  );
  return new;
end;
$function$;
