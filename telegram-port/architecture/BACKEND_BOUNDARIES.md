# Rozhinagram backend boundaries

This document defines the adapter seam for the isolated Telegram UI port. No live backend is configured.

## Runtime modes

- `LOCAL_MOCK`: default for this experiment. Uses deterministic in-memory/demo data only.
- `ISOLATED_BACKEND`: disabled until a separately approved isolated backend and credentials exist.
- There is intentionally no `PRODUCTION_FALLBACK` mode.

## Required interfaces

The presentation layer must depend on domain repositories/use cases, never on Supabase SDK objects, Telegram TLObjects, MTProto controllers, Firebase APIs, or Pushy SDK classes directly.

| Contract | Owns | Must not own |
|---|---|---|
| AuthRepository | Rozhinagram sign-in/session/profile identity | Telegram login or production credentials |
| ChatRepository | chat list, history, send/edit/delete, read state, typing/presence | MTProto/TL types |
| ContactsRepository | contact search and sync | Telegram contacts |
| MediaRepository | upload/download, cache metadata, attachment lifecycle | Telegram file IDs |
| PushRegistrationRepository | Pushy token registration and preferences | Firebase tokens |
| RealtimeRepository | message/presence event stream | Telegram update dispatcher |

## Safety rules

- Missing isolated credentials must fail closed into local mock mode.
- Never read production secrets from the production app's local.properties, BuildVars, CI secrets, or Supabase project.
- Never run schema migrations from this branch against production.
- Pushy registration must be opt-in/configured for a separately isolated backend; do not register real devices against production from this prototype.
- Keep provider-specific DTOs inside adapter implementations and map them into domain models.
