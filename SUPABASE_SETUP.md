# Supabase Setup (High App)

The app uses Supabase for email/password auth, profiles, connections, verification requests, and chat.
Everything below is **already applied** to project `vadwrlrbsrtgorvdafrw`.

## Config in the app
`app/src/main/java/com/example/highapp/AppConstants.java`:
- `SUPABASE_URL` = `https://vadwrlrbsrtgorvdafrw.supabase.co`
- `SUPABASE_ANON_KEY` = `sb_publishable_lmruCWzkBBXd-rcKrlwuTw_iDF3Ucet`
- `ADMIN_EMAIL` = `evan.dockter@outlook.com`

## Database
Applied migrations:
- `20261222000000_init_highapp_schema` — tables + initial RLS
- `20261222000001_harden_highapp_rls` — private helper functions, Data API grants, initplan/RLS fixes

Tables: `profiles`, `verification_requests`, `connections`, `messages` (all RLS enabled).
`supabase_setup.sql` is a readable copy of the final schema for reference.

Security rules:
- Profiles are visible only to the owner, admins, and people in the same school + district.
- Verification requests are visible to the owner and admins; only admins can approve/reject.
- Messages are visible only to chat participants (and admins), and you must be connected to send.
- Helper functions live in the unexposed `private` schema.

## Auth & first run
- Email provider is enabled; **email confirmation is on** (`mailer_autoconfirm: false`).
  - Create an account in the app, confirm via the email link, then sign in.
- To get Admin access, create/sign in with `evan.dockter@outlook.com` (and confirm that email).
- **Site URL**: Supabase defaults to `http://localhost:3000`, so confirmation links open a browser tab that says "localhost refused to connect" *after* the email has already been confirmed. To avoid that, set **Dashboard → Authentication → URL Configuration → Site URL** to a real URL (or a custom scheme like `highapp://login`) and add it to **Redirect URLs**. The app itself signs in with email/password and does not depend on this redirect.
- Chat refreshes by polling Supabase every ~2.5 seconds.

## Build
Open `C:\Users\evand\AndroidStudioProjects\highapp` in Android Studio, sync Gradle, and Run.
