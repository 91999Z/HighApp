-- Supabase SQL setup for High App
-- Already applied to project vadwrlrbsrtgorvdafrw via migrations:
--   20261222000000_init_highapp_schema
--   20261222000001_harden_highapp_rls
-- Kept here as a readable reference of the final schema.

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text,
  name text,
  grade text,
  district text,
  school text,
  interests text,
  bio text,
  updated_at bigint
);

create table if not exists public.verification_requests (
  user_id uuid primary key references auth.users(id) on delete cascade,
  name text,
  email text,
  grade text,
  district text,
  school text,
  student_id text,
  id_photo_path text,
  status text not null default 'pending' check (status in ('pending','approved','rejected')),
  submitted_at bigint,
  reviewed_at bigint
);

create table if not exists public.connection_requests (
  id bigserial primary key,
  from_user uuid not null references auth.users(id) on delete cascade,
  to_user uuid not null references auth.users(id) on delete cascade,
  status text not null default 'pending' check (status in ('pending','accepted','declined','cancelled')),
  created_at bigint not null default (extract(epoch from now()) * 1000)::bigint,
  responded_at bigint,
  constraint connection_requests_no_self check (from_user <> to_user),
  constraint connection_requests_pair_unique unique (from_user, to_user)
);

create index if not exists idx_connection_requests_to on public.connection_requests(to_user, status);
create index if not exists idx_connection_requests_from on public.connection_requests(from_user, status);

create table if not exists public.connections (
  user_id uuid not null references auth.users(id) on delete cascade,
  connected_user_id uuid not null references auth.users(id) on delete cascade,
  created_at bigint,
  primary key (user_id, connected_user_id)
);

create table if not exists public.messages (
  id bigserial primary key,
  chat_id text not null,
  sender_id uuid not null references auth.users(id) on delete cascade,
  sender_name text,
  text text not null,
  created_at bigint not null
);

create index if not exists idx_messages_chat_created on public.messages(chat_id, created_at);
create index if not exists idx_messages_sender_id on public.messages(sender_id);
create index if not exists idx_profiles_school_district on public.profiles(school, district);
create index if not exists idx_connections_connected_user_id on public.connections(connected_user_id);

alter table public.profiles enable row level security;
alter table public.verification_requests enable row level security;
alter table public.connections enable row level security;
alter table public.messages enable row level security;

-- Helpers in an unexposed schema; keep admin email in sync with AppConstants.ADMIN_EMAIL
create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to authenticated;

create or replace function private.is_admin()
returns boolean language sql stable security definer set search_path = public as $$
  select coalesce(auth.jwt() ->> 'email', '') = 'evan.dockter@outlook.com';
$$;

create or replace function private.my_school()
returns text language sql stable security definer set search_path = public as $$
  select school from public.profiles where id = (select auth.uid());
$$;

create or replace function private.my_district()
returns text language sql stable security definer set search_path = public as $$
  select district from public.profiles where id = (select auth.uid());
$$;

create or replace function private.is_connected(other uuid)
returns boolean language sql stable security definer set search_path = public as $$
  select exists (
    select 1 from public.connections
    where (user_id = (select auth.uid()) and connected_user_id = other)
       or (user_id = other and connected_user_id = (select auth.uid()))
  );
$$;

revoke all on function private.is_admin() from public, anon;
revoke all on function private.my_school() from public, anon;
revoke all on function private.my_district() from public, anon;
revoke all on function private.is_connected(uuid) from public, anon;
grant execute on function private.is_admin() to authenticated;
grant execute on function private.my_school() to authenticated;
grant execute on function private.my_district() to authenticated;
grant execute on function private.is_connected(uuid) to authenticated;

-- Data API table privileges (RLS still restricts rows)
grant select, insert, update, delete on
  public.profiles, public.verification_requests, public.connection_requests, public.connections, public.messages
  to authenticated;
grant usage, select on all sequences in schema public to authenticated;

-- PROFILES: own row, same school/district, or admin
create policy "profiles_select_school_or_admin" on public.profiles
for select to authenticated
using (
  (select auth.uid()) = id
  or private.is_admin()
  or (school = private.my_school() and district = private.my_district())
);
create policy "profiles_insert_own" on public.profiles
for insert to authenticated
with check ((select auth.uid()) = id);
create policy "profiles_update_own" on public.profiles
for update to authenticated
using ((select auth.uid()) = id)
with check ((select auth.uid()) = id);

-- VERIFICATION REQUESTS: students submit/resubmit pending; only admin approves/rejects
create policy "verifications_select_own_or_admin" on public.verification_requests
for select to authenticated
using ((select auth.uid()) = user_id or private.is_admin());
create policy "verifications_insert_own" on public.verification_requests
for insert to authenticated
with check ((select auth.uid()) = user_id and status = 'pending');
create policy "verifications_update_own_pending_or_admin" on public.verification_requests
for update to authenticated
using (
  ((select auth.uid()) = user_id and status in ('pending', 'rejected'))
  or private.is_admin()
)
with check (
  ((select auth.uid()) = user_id and status = 'pending')
  or private.is_admin()
);

-- CONNECTION REQUESTS: mutual consent before chat opens
create policy "connection_requests_select_participants_or_admin" on public.connection_requests
for select to authenticated
using (from_user = (select auth.uid()) or to_user = (select auth.uid()) or private.is_admin());
create policy "connection_requests_insert_own" on public.connection_requests
for insert to authenticated
with check (from_user = (select auth.uid()) and status = 'pending');
create policy "connection_requests_respond_recipient_or_admin" on public.connection_requests
for update to authenticated
using (
  (to_user = (select auth.uid()) and status = 'pending')
  or (from_user = (select auth.uid()) and status = 'pending')
  or private.is_admin()
)
with check (
  (to_user = (select auth.uid()) and status in ('accepted','declined'))
  or (from_user = (select auth.uid()) and status = 'cancelled')
  or private.is_admin()
);
create policy "connection_requests_delete_participants_or_admin" on public.connection_requests
for delete to authenticated
using (from_user = (select auth.uid()) or to_user = (select auth.uid()) or private.is_admin());

create or replace function private.create_connections_on_accept()
returns trigger
language plpgsql
security definer
set search_path to 'public'
as $$
begin
  if new.status = 'accepted' and old.status = 'pending' then
    insert into public.connections (user_id, connected_user_id, created_at)
    values (new.from_user, new.to_user, (extract(epoch from now()) * 1000)::bigint),
           (new.to_user, new.from_user, (extract(epoch from now()) * 1000)::bigint)
    on conflict do nothing;
  end if;
  return new;
end;
$$;
drop trigger if exists trg_create_connections_on_accept on public.connection_requests;
create trigger trg_create_connections_on_accept
after update of status on public.connection_requests
for each row execute function private.create_connections_on_accept();
revoke all on function private.create_connections_on_accept() from public, anon;
grant execute on function private.create_connections_on_accept() to authenticated;

-- CONNECTIONS
create policy "connections_select_own" on public.connections
for select to authenticated
using ((select auth.uid()) = user_id);
create policy "connections_insert_own" on public.connections
for insert to authenticated
with check ((select auth.uid()) = user_id);
create policy "connections_delete_own" on public.connections
for delete to authenticated
using ((select auth.uid()) = user_id);

-- MESSAGES: participants (or admin) can read; must be connected to send
create policy "messages_select_participant_or_admin" on public.messages
for select to authenticated
using (
  private.is_admin()
  or split_part(chat_id, '_', 1) = (select auth.uid())::text
  or split_part(chat_id, '_', 2) = (select auth.uid())::text
);
create policy "messages_insert_connected_participant" on public.messages
for insert to authenticated
with check (
  sender_id = (select auth.uid())
  and private.is_connected(
    case when split_part(chat_id, '_', 1) = (select auth.uid())::text
         then nullif(split_part(chat_id, '_', 2), '')::uuid
         else nullif(split_part(chat_id, '_', 1), '')::uuid end
  )
);

-- PRIVATE STORAGE: student ID / license photos (owner + admin only)
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values (
  'verification-ids', 'verification-ids', false, 5242880,
  array['image/jpeg','image/png','image/webp','image/heic','image/heif']
)
on conflict (id) do update set
  public = excluded.public,
  file_size_limit = excluded.file_size_limit,
  allowed_mime_types = excluded.allowed_mime_types;

create policy "verification_ids_insert_own" on storage.objects
for insert to authenticated
with check (bucket_id = 'verification-ids' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "verification_ids_select_own_or_admin" on storage.objects
for select to authenticated
using (bucket_id = 'verification-ids'
  and ((storage.foldername(name))[1] = (select auth.uid())::text or private.is_admin()));
create policy "verification_ids_update_own" on storage.objects
for update to authenticated
using (bucket_id = 'verification-ids' and (storage.foldername(name))[1] = (select auth.uid())::text)
with check (bucket_id = 'verification-ids' and (storage.foldername(name))[1] = (select auth.uid())::text);
create policy "verification_ids_delete_own" on storage.objects
for delete to authenticated
using (bucket_id = 'verification-ids' and (storage.foldername(name))[1] = (select auth.uid())::text);
