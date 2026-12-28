# Telegram open-source reuse plan

Rozhinagram is an independent messenger with its own accounts, API and message storage. Upstream Telegram projects are used only where their architecture and licensing fit this product.

## Official upstreams

| Upstream | Official source | License | Intended use |
|---|---|---|---|
| Telegram for Android | https://github.com/DrKLO/Telegram | GNU GPL v2 or later | Inspect and selectively port Android UI/media components when their dependencies can be isolated. Any copied/derived GPL component must retain notices and the resulting distribution must meet GPL source and license obligations. |
| TDLib | https://github.com/tdlib/td | Boost Software License 1.0 | Candidate only if Rozhinagram intentionally becomes a Telegram-network client. TDLib speaks Telegram's client API; it is not a transport adapter for Rozhinagram's private REST/PostgreSQL backend. |

Official licensing overview: https://telegram.org/apps/android

## Architecture decision

- Keep Rozhinagram accounts, custom backend, Pushy delivery and message data independent.
- Do not add TDLib to the APK merely for branding or UI. It would connect to Telegram's network, not the existing Rozhinagram API.
- Prefer small, auditable upstream components over importing the entire Telegram Android application into the Compose app.
- Before copying a source file, record its exact upstream path, revision, license header, modifications and required notices in `THIRD_PARTY_NOTICES.md`.
- Keep the existing Persian RTL, accepted emoji placement and Pushy behavior covered by regression checks during any UI port.

## Current implementation boundary

The current TGPORT branch remains a Compose client with a provider-neutral domain layer and an independent HTTP backend. Its group/channel screens and messaging API are Rozhinagram-native implementations; they are not claimed to be copied Telegram source code. The upstream port is a separate, license-controlled workstream.
