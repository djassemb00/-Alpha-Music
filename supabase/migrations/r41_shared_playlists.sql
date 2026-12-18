-- AlphaMusic R41 — shared (collaborative) playlists — REPAIR variant.
-- Idempotent: run in the Supabase SQL editor even if tables already exist.
-- Fixes error42501 (RLS insert rejection) caused by a missing owner_id
-- default or stale policies.

create table if not exists public.shared_playlists (
  id uuid primary key default gen_random_uuid(),
  owner_id uuid not null default auth.uid(),
  name text not null,
  created_at timestamptz not null default now()
);

create table if not exists public.shared_playlist_songs (
  id uuid primary key default gen_random_uuid(),
  playlist_id uuid not null references public.shared_playlists (id) on delete cascade,
  media_id text not null default '',
  title text not null,
  artist text not null default '',
  album text not null default '',
  artwork_uri text,
  duration_ms bigint not null default 0,
  position integer not null default 0,
  added_by uuid default auth.uid(),
  created_at timestamptz not null default now()
);

-- Older installs: add missing columns, then FORCE the owner default even
-- when owner_id already existed without one, and backfill NULL owners.
do $$
begin
  if not exists (
    select 1 from information_schema.columns
    where table_schema = 'public' and table_name = 'shared_playlists'
      and column_name = 'owner_id'
  ) then
    alter table public.shared_playlists add column owner_id uuid;
  end if;
  alter table public.shared_playlists alter column owner_id set default auth.uid();
  update public.shared_playlists set owner_id = auth.uid() where owner_id is null;
end $$;

alter table public.shared_playlist_songs add column if not exists media_id text not null default '';
alter table public.shared_playlist_songs add column if not exists added_by uuid;
alter table public.shared_playlist_songs alter column added_by set default auth.uid();

create index if not exists shared_songs_playlist_idx
  on public.shared_playlist_songs (playlist_id);

alter table public.shared_playlists enable row level security;
alter table public.shared_playlist_songs enable row level security;

-- Drop EVERY existing policy on both tables (stale R39 policies included).
do $$
declare pol record;
begin
  for pol in
    select policyname, tablename from pg_policies
    where schemaname = 'public'
      and tablename in ('shared_playlists', 'shared_playlist_songs')
  loop
    execute format('drop policy %I on public.%I', pol.policyname, pol.tablename);
  end loop;
end $$;

create policy "shared_playlists_select" on public.shared_playlists
  for select to authenticated using (true);
create policy "shared_playlists_insert" on public.shared_playlists
  for insert to authenticated with check (owner_id = (select auth.uid()));
create policy "shared_playlists_update" on public.shared_playlists
  for update to authenticated using (owner_id = (select auth.uid()));
create policy "shared_playlists_delete" on public.shared_playlists
  for delete to authenticated using (owner_id = (select auth.uid()));
create policy "shared_songs_select" on public.shared_playlist_songs
  for select to authenticated using (true);
create policy "shared_songs_insert" on public.shared_playlist_songs
  for insert to authenticated with check (true);
