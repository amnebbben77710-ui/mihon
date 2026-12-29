-- Secure RPC API for global manga rankings.
-- Apply after 202612290001_global_manga_rankings.sql.
drop view if exists public.global_manga_rankings;

alter table public.ranking_read_events
    add column if not exists event_key uuid;

-- Backfill existing rows before enforcing idempotency.
update public.ranking_read_events set event_key = id where event_key is null;
alter table public.ranking_read_events alter column event_key set not null;
create unique index if not exists ranking_read_events_user_event_key
    on public.ranking_read_events (user_id, event_key);

-- No direct access to individual events from client roles.
drop policy if exists "Users submit own reading events" on public.ranking_read_events;
revoke all on public.ranking_read_events from anon, authenticated;
revoke all on public.ranking_manga from anon, authenticated;

create or replace function public.submit_manga_reading_event(
    p_event_key uuid,
    p_source_id bigint,
    p_manga_url text,
    p_title text,
    p_cover_url text,
    p_chapters_read integer,
    p_duration_seconds integer
)
returns boolean
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
    v_user_id uuid := auth.uid();
    v_manga_id uuid;
begin
    if v_user_id is null then
        raise exception 'Authentication required';
    end if;
    if p_event_key is null or p_source_id is null or
       length(coalesce(p_manga_url, '')) = 0 or
       length(coalesce(p_title, '')) = 0 then
        raise exception 'Missing manga/event metadata';
    end if;
    if p_chapters_read is null or p_chapters_read < 0 or p_chapters_read > 30 then
        raise exception 'Invalid chapter count';
    end if;
    if p_duration_seconds is null or p_duration_seconds < 0 or p_duration_seconds > 7200 then
        raise exception 'Invalid reading duration';
    end if;

    insert into public.ranking_manga(source_id, manga_url, title, cover_url)
    values (p_source_id, p_manga_url, left(p_title, 300), nullif(left(p_cover_url, 2000), ''))
    on conflict (source_id, manga_url) do update
      set title = excluded.title,
          cover_url = coalesce(excluded.cover_url, ranking_manga.cover_url)
    returning id into v_manga_id;

    insert into public.ranking_read_events(
        user_id, manga_id, event_key, chapters_read, duration_seconds
    )
    values (v_user_id, v_manga_id, p_event_key, p_chapters_read, p_duration_seconds)
    on conflict (user_id, event_key) do nothing;

    return true;
end;
$$;

create or replace function public.get_global_manga_rankings(
    p_sort text default 'chapters',
    p_limit integer default 100
)
returns table (
    manga_id uuid,
    source_id bigint,
    manga_url text,
    title text,
    cover_url text,
    chapters_read bigint,
    reading_hours numeric,
    reader_count bigint
)
language sql
stable
security definer
set search_path = public, pg_temp
as $$
    select
        m.id,
        m.source_id,
        m.manga_url,
        m.title,
        m.cover_url,
        coalesce(sum(e.chapters_read), 0)::bigint,
        round(coalesce(sum(e.duration_seconds), 0)::numeric / 3600, 2),
        count(distinct e.user_id)::bigint
    from public.ranking_manga m
    left join public.ranking_read_events e on e.manga_id = m.id
    group by m.id
    order by
        case when lower(coalesce(p_sort, 'chapters')) = 'hours'
             then coalesce(sum(e.duration_seconds), 0) end desc nulls last,
        case when lower(coalesce(p_sort, 'chapters')) <> 'hours'
             then coalesce(sum(e.chapters_read), 0) end desc nulls last,
        m.title asc
    limit least(greatest(coalesce(p_limit, 100), 1), 100);
$$;

revoke all on function public.submit_manga_reading_event(uuid,bigint,text,text,text,integer,integer) from public;
revoke all on function public.get_global_manga_rankings(text,integer) from public;
grant execute on function public.submit_manga_reading_event(uuid,bigint,text,text,text,integer,integer) to authenticated;
grant execute on function public.get_global_manga_rankings(text,integer) to anon, authenticated;
