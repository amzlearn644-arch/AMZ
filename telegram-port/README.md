# Rozhinagram Telegram Client Port (TGPORT-7K29)

This is an isolated experimental Android client track. It does not replace or modify the production Rozhinagram app.

## Source baseline

- Upstream: https://github.com/TelegramMessenger/Telegram-Android
- Pinned upstream commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Upstream license: GNU GPL-2.0 (see upstream LICENSE and THIRD_PARTY_NOTICES.md).
- This source is included as a Git submodule at `vendor/Telegram-Android`. Clone this branch with submodules enabled.

## Goal

Create a separate Rozhinagram-branded Android client using as much of Telegram's proven Android UI and client implementation as is practical, while retaining Rozhinagram's own backend identity:

- Supabase Auth, Postgres, Realtime, Storage and Edge Functions
- Pushy notifications (not Firebase)
- Rozhinagram user accounts, profiles, groups, channels and media
- Persian RTL and English localization
- Original Rozhinagram branding and app identity

## Important architecture boundary

Telegram's Android client is designed for Telegram's MTProto services. It is not a drop-in UI library for a Supabase-backed app. The port must explicitly replace/adapt service boundaries (authentication, message transport, contacts, media, presence, push notifications, groups/channels). Do not point this app at Telegram's production services or embed Telegram API credentials.

## Port plan

1. Inventory Telegram UI/components and their dependencies.
2. Identify self-contained UI/features that can be reused without importing MTProto assumptions.
3. Build a separate application ID, package namespace, app icon and signing configuration.
4. Implement a Rozhinagram backend adapter for Supabase and Pushy.
5. Port and test features in small vertical slices: navigation/chat list, conversation UI, composer/reply, media, calls only if backend support exists, groups/channels, settings.
6. Verify GPL-2.0 compliance and publish corresponding source for distributed binaries.

## Safety rules

- Never merge this experiment into the production branch without explicit approval.
- Never edit production Supabase project configuration or production data from this branch.
- Do not copy Telegram branding, logo, or imply this is an official Telegram app.
- Do not copy dummy release keys, sample secrets, Firebase config, or upstream production credentials.
- Keep a clear third-party notices and source-offer record.
