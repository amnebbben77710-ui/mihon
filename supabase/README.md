# Global and local manga rankings

This repository now includes the initial Supabase database migration for global rankings.

## Global ranking backend

1. Create a Supabase project.
2. Open **SQL Editor** in the Supabase dashboard.
3. Run the SQL in `supabase/migrations/202612290001_global_manga_rankings.sql`.
4. Configure Supabase URL and the publishable/anon key in the Android app's build configuration only after the app integration is implemented.

The migration creates:
- `ranking_manga`: manga identity and display metadata.
- `ranking_read_events`: per-user chapter and reading-duration events.
- `global_manga_rankings`: aggregate totals, reading hours, and distinct reader count.

Individual reading events are not publicly readable. The leaderboard exposes aggregated data only. Event insertion requires a signed-in Supabase user and the event's user ID must match the authenticated account.

## Local ranking

Local rankings should be computed from the device's own library and reading history. They do not require Supabase or an account.

## Important implementation status

This is the backend schema foundation only. The Android sign-in flow, session tracking, event upload, leaderboard screen, and local ranking screen are not wired into the app yet. Do not treat global rankings as live until those client features are implemented and tested. Never put a Supabase service-role key in the Android application; use only the publishable/anon key with RLS enabled.
