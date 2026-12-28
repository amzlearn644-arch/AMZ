# Rozhinagram — Telegram UI/Client Port Experiment (TGPORT-7K29)

This isolated branch is an experimental development track for a new Rozhinagram Android app. The app's display name remains **Rozhinagram**. It is not a replacement for the production app and must never be merged into the production branch without explicit approval.

## Branch and backend isolation

- Git branch: `experiment/tgport-7k29`
- Project code: `TGPORT-7K29`
- Supabase: **no paid Supabase branch will be created**. For now, do not connect this experimental app to production Supabase, do not run migrations, and do not write to production tables or data.
- Keep backend integration behind an adapter/interface. A standalone authentication API scaffold now exists in `backend/`; it is not deployed and has no database provisioned. Never silently fall back to production credentials.

## Telegram source

- Upstream Android source: https://github.com/TelegramMessenger/Telegram-Android
- Pinned upstream commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Included as a Git submodule: `telegram-port/vendor/Telegram-Android`
- Upstream license: GPL-2.0. Read upstream `LICENSE` and `THIRD_PARTY_NOTICES.md` before copying, modifying, or distributing code.

## Product goal

Make Rozhinagram's experience as close as practical to Telegram by reusing and adapting available Telegram Android code wherever technically and legally appropriate. Keep the product identity **Rozhinagram**, not Telegram.

Prioritize reuse of mature UI and interaction components: chat list, conversation screen, message bubbles, composer, reply/forward interactions, media viewer and picker, attachment flows, profile screens, settings, themes, animations, and localization infrastructure. Do not assume every Telegram subsystem can be reused unchanged.

## Backend architecture

Rozhinagram must retain its own service identity and eventually integrate with its own:
- Supabase Auth, Postgres, Realtime, Storage and Edge Functions
- Pushy notifications (not Firebase)
- User accounts, profiles, contacts, groups, channels and media

Telegram's client is built around MTProto and Telegram's own backend. It is not a drop-in UI library for Supabase. Identify and isolate service boundaries before porting. Never connect to Telegram's production services, use Telegram API credentials, or ship upstream dummy secrets/configuration.

## App identity

- Display name: `Rozhinagram`
- Use a new experimental Android application ID/package namespace and separate signing config, distinct from production.
- Keep Rozhinagram branding; do not use Telegram's name/logo or imply official affiliation.

## Experimental app shell

A standalone Android Studio project now lives in `telegram-port/`. Open that folder directly to work on the isolated prototype. It uses a separate application ID (`com.rozhinagram.experimental.tgport`), Persian RTL Compose UI, and the in-memory repository implementation. It intentionally has no network permission, Supabase/Firebase/Pushy dependency, or production credentials. The current shell now includes a no-SMS onboarding prototype using an 11-digit Iranian mobile number (`09xxxxxxxxx`) and a unique-style username field, local chat browsing, local text sending, chat search, contact search (minimum three characters), and a capability/status screen. The onboarding now has registration and login screens. The mock auth adapter enforces unique phone/username values within its in-memory process, requires an 8-character password, and hashes passwords with per-account random salts using PBKDF2-HMAC-SHA256. Login accepts either phone or username. This is still a local demonstration only: accounts reset with process restart, usernames are not globally reserved, phone ownership is not verified, and there is no cross-device login or production-grade server session. A standalone no-SMS authentication API scaffold has since been added under `backend/` with PostgreSQL schema, Argon2id password hashing, phone-or-username login, access/refresh sessions and rate limits. It is source-only: no database or hosting has been provisioned, and the Android app is not yet connected to it. The mock layer remains a separate demo. All records are mock data in memory; no account, cross-device messaging, media transfer, or push delivery is implemented. It remains a UI/data-flow prototype, not an online messenger.

## Work sequence

1. Inspect upstream project structure, modules, dependencies, licenses and build requirements.
2. Build the upstream client in isolation to establish a reproducible baseline.
3. Inventory reusable UI/features and their MTProto dependencies.
4. Create a separate Rozhinagram app shell and app identity.
5. Port UI/features incrementally behind backend interfaces, initially using local mocks.
6. Deploy and configure the standalone authentication API only after an isolated PostgreSQL host and its costs/retention policy are explicitly approved; then wire the Android auth adapter. Supabase and Pushy remain separate future integrations.
7. Test RTL Persian, English, notifications, media, lifecycle and accessibility before any release.

## Non-negotiable safeguards

- Do not change production app code, APKs, releases, Git branch, or Supabase data/configuration.
- Do not create a paid Supabase branch unless the user explicitly changes this instruction and approves the displayed cost.
- Do not claim a successful build or device test unless it was actually run.
- Keep source attribution and GPL compliance records. If a modified GPL-covered app is distributed, comply with source-code availability and license-notice requirements.


Validation note: the isolated CI workflow runs JVM repository tests and assembles the debug APK. Coroutine test support is included in the adapter-contract test classpath. It intentionally does not initialize the Telegram upstream submodule or access any production backend.
