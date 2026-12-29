# Rozhinagram — Telegram UI/Client Port Experiment (TGPORT-7K29)

This isolated branch is an experimental development track for Rozhinagram. It does not replace the production app and must not be merged into the production branch without explicit approval.

## Branch and backend

- Git branch: `experiment/tgport-7k29`
- Android project: `telegram-port/`
- Application ID: `com.rozhinagram.experimental.tgport` (separate installation)
- Existing Supabase project: `jpimozrtiganabybumcp` (EU West)
- The user explicitly requested reuse of the existing Supabase database. The experimental app now uses the existing Android client's Supabase Auth, PostgREST, Realtime and Storage implementation.
- Existing Supabase tables, policies, RPCs and Edge Functions are reused. Do not reset/truncate data or run broad/unreviewed migrations. Only add a narrowly scoped, reviewed migration if inspection proves one is required.
- The standalone API scaffold in `backend/` is retained as historical experimental code but is not deployed or used by the connected Android app.

## Telegram source

- Upstream Android source: https://github.com/TelegramMessenger/Telegram-Android
- Pinned upstream commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Included as a Git submodule: `telegram-port/vendor/Telegram-Android`
- Upstream license: GPL-2.0-or-later. Read upstream `LICENSE` and third-party notices before copying, modifying, or distributing code.

Reuse mature Telegram UI and interaction components selectively where their dependencies can be isolated. Telegram's client is built around MTProto and Telegram's own backend; it is not a drop-in Supabase client or Compose UI library. Never connect Rozhinagram to Telegram's production services, use Telegram API credentials, or ship upstream dummy secrets/configuration.

Keep the product identity **Rozhinagram**, not Telegram. Preserve source attribution and GPL compliance obligations for every reused component.

## Current integration

The experimental Android module reuses the established source, manifest, resources and assets from `android-messenger/app/src/main`, but builds under its own application ID. This gives the isolated installation the existing client implementation for no-SMS username/phone login, profiles, contacts, conversations, groups/channels, messages, media, receipts, settings and Pushy integration instead of maintaining a second mock implementation.

The existing database already contains the required messaging tables and RLS is enabled on the public application tables. The current connection step does not modify the database schema or existing records. The Supabase publishable key is public client configuration; no `service_role` key, database password or Pushy secret may enter the Android app.

## Non-negotiable safeguards

- Do not change the production application ID, release artifacts, production branch or production releases.
- Keep the experimental app's application ID separate so it cannot overwrite the production installation.
- Never expose service-role keys, database passwords or Pushy secret keys in Android code or the repository.
- Preserve row-level security and authorization checks. Do not solve access problems by disabling RLS.
- Do not claim successful device testing unless it was actually performed.
- Keep Telegram GPL notices and source availability obligations for any reused GPL-covered code.

## Validation

CI compiles the experimental Android module and runs its configured tests. A successful build alone does not prove live sign-in, two-device messaging, media upload/download, Realtime recovery or Pushy background delivery. Those require runtime tests with real accounts and devices.
