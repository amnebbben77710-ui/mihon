# Global and local manga rankings

## What is included

- Local ranking uses the app's existing library and per-manga history durations stored on the device.
- Global ranking uses Supabase RPCs and aggregates across signed-in app users.
- The public leaderboard returns only manga-level totals and distinct reader counts; raw user reading events are not exposed.
- Reading-event submissions are authenticated, bounded, and idempotent using a client-generated UUID.

## Supabase setup

1. Create a Supabase project.
2. In **Authentication → Providers**, enable **Anonymous Sign-Ins** if the app is configured to use anonymous accounts. Anonymous accounts are per installation unless the user links an identity; clearing app data can lose the anonymous session.
3. Open **SQL Editor** and run migrations in order:
   - `202612290001_global_manga_rankings.sql`
   - `202612290002_secure_ranking_api.sql`
4. Copy the project URL and publishable (or legacy anon) key. These are client-side values, not passwords.
5. For local builds, add the following to untracked `local.properties` or Gradle properties (never commit real project values):
   ```properties
   SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
   SUPABASE_ANON_KEY=YOUR_PUBLISHABLE_OR_ANON_KEY
   ```
   The Android client must use only the publishable/anon key. Never put a service-role key in an APK or repository.

## RPC API

- `POST /rest/v1/rpc/get_global_manga_rankings` with `{"p_sort":"chapters","p_limit":100}` or `{"p_sort":"hours","p_limit":100}`.
- `POST /rest/v1/rpc/submit_manga_reading_event` requires a valid Supabase user access token and accepts:
  `p_event_key`, `p_source_id`, `p_manga_url`, `p_title`, `p_cover_url`, `p_chapters_read`, `p_duration_seconds`.
- Generate one UUID per reading session and reuse it for retries. Do not submit events when incognito mode is active.
- Submit only completed chapter-read changes and measured active reading time; never infer reading time from time the reader is merely open.

## Integration status

The app branch adds the local ranking screen and a global leaderboard reader. Global results require configuring the Supabase URL/key and applying both migrations. Authenticated upload of reading events still requires a Supabase sign-in/session flow and reader-session instrumentation; global totals will remain empty until contributions are implemented and users opt in. The Supabase project itself must be created by the account owner.

## Data and privacy

Reading statistics are shared in aggregate for the global leaderboard. Do not send manga titles or reading events without clearly informing the user and providing an opt-out. Incognito sessions must never be uploaded. Users should be able to disable global contribution independently from local rankings.
