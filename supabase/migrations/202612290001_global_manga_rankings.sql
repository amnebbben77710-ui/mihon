-- Global manga ranking backend for Mihon
-- Apply this migration in the Supabase SQL Editor.
create extension if not exists pgcrypto;

create table if not exists public.ranking_manga (
    id uuid primary key default gen_random_uuid(),
    source_id bigint not null,
    manga_url text not null,
    title text not null,
    cover_url text,
    created_at timestamptz not null default now(),
    unique (source_id, manga_url)
);

create table if not exists public.ranking_read_events (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references auth.users(id) on delete cascade,
    manga_id uuid not null references public.ranking_manga(id) on delete cascade,
    chapters_read integer not null default 0 check (chapters_read between 0 and 500),
    duration_seconds integer not null default 0 check (duration_seconds between 0 and 14400),
    created_at timestamptz not null default now()
);

create index if not exists ranking_read_events_manga_idx
    on public.ranking_read_events (manga_id, created_at desc);
create index if not exists ranking_read_events_user_idx
    on public.ranking_read_events (user_id, created_at desc);

alter table public.ranking_manga enable row level security;
alter table public.ranking_read_events enable row level security;

-- Manga metadata is public; individual reading events are never directly exposed.
drop policy if exists "Ranking manga is readable" on public.ranking_manga;
create policy "Ranking manga is readable"
    on public.ranking_manga for select using (true);

-- Authenticated clients may submit events only for their own account.
drop policy if exists "Users submit own reading events" on public.ranking_read_events;
create policy "Users submit own reading events"
    on public.ranking_read_events for insert to authenticated
    with check (auth.uid() = user_id);

-- Aggregated leaderboard: only totals and manga metadata are exposed.
create or replace view public.global_manga_rankings
with (security_invoker = true) as
select
    m.id as manga_id,
    m.source_id,
    m.manga_url,
    m.title,
    m.cover_url,
    coalesce(sum(e.chapters_read), 0)::bigint as chapters_read,
    round(coalesce(sum(e.duration_seconds), 0)::numeric / 3600, 2) as reading_hours,
    count(distinct e.user_id)::bigint as reader_count
from public.ranking_manga m
left join public.ranking_read_events e on e.manga_id = m.id
group by m.id, m.source_id, m.manga_url, m.title, m.cover_url;

grant select on public.ranking_manga to anon, authenticated;
grant select on public.global_manga_rankings to anon, authenticated;
grant insert on public.ranking_read_events to authenticated;
