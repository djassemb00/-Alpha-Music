-- AlphaMusic R41 — shared (collaborative) playlists.
-- Idempotent: safe to run multiple times in the Supabase SQL editor.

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

-- Older installs may lack newer columns.
alter table public.shared_playlists add column if not exists owner_id uuid default auth.uid();
alter table public.shared_playlist_songs add column if not exists media_id text not null default '';
alter table public.shared_playlist_songs add column if not exists added_by uuid;

create index if not exists shared_songs_playlist_idx
  on public.shared_playlist_songs (playlist_id);

alter table public.shared_playlists enable row level security;
alter table public.shared_playlist_songs enable row level security;

drop policy if exists "shared_playlists_select" on public.shared_playlists;
create policy "shared_playlists_select" on public.shared_playlists
  for select to authenticated using (true);

drop policy if exists "shared_playlists_insert" on public.shared_playlists;
create policy "shared_playlists_insert" on public.shared_playlists
  for insert to authenticated with check (owner_id = (select auth.uid()));

drop policy if exists "shared_playlists_update" on public.shared_playlists;
create policy "shared_playlists_update" on public.shared_playlists
  for update to authenticated using (owner_id = (select auth.uid()));

drop policy if exists "shared_playlists_delete" on public.shared_playlists;
create policy "shared_playlists_delete" on public.shared_playlists
  for delete to authenticated using (owner_id = (select auth.uid()));

drop policy if exists "shared_songs_select" on public.shared_playlist_songs;
create policy "shared_songs_select" on public.shared_playlist_songs
  for select to authenticated using (true);

drop policy if exists "shared_songs_insert" on public.shared_playlist_songs;
create policy "shared_songs_insert" on public.shared_playlist_songs
  for insert to authenticated with check (true);
