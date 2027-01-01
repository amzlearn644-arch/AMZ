# Rozhinagram TGPORT-7K29 Android app

This experimental Android installation now uses the existing Rozhinagram Android client implementation and the existing Supabase project. It is intentionally installed alongside (not over) the production application.

- Android application ID: `com.rozhinagram.experimental.tgport`
- Kotlin namespace: `com.amz.messenger` (keeps existing source and generated resource references compatible)
- Min SDK: 26; compile/target SDK: 36
- UI: existing Kotlin + Jetpack Compose Rozhinagram client, including Persian RTL handling
- Backend: existing Supabase project `jpimozrtiganabybumcp`
- Supabase modules: Auth, PostgREST, Realtime and Storage
- Push notifications: existing Pushy integration; no Firebase migration
- Telegram upstream: pinned source submodule is retained under `../vendor/Telegram-Android`

## Code reuse and connection

The module source set reuses the already integrated implementation from `../../android-messenger/app/src/main` (Kotlin sources, Android manifest, resources and assets). This avoids maintaining a second implementation of authentication, chats, messages, media and push registration.

The app connects to the existing Supabase API URL with its public publishable key. Authorization must continue to be enforced by Supabase Auth and row-level security. The Android app must never contain a `service_role` key, database password, Pushy secret or other server secret.

Existing account, profile, conversation, message, receipt, device-registration, storage and Edge Function infrastructure is reused. No database schema migration is required for this first connection step. Do not reset, truncate, rename or delete existing data.

## Push notifications

The experimental package explicitly selects the existing production Pushy app identity (`com.rozhinagram.app`) before Pushy is initialized, while keeping the Pushy secret API key server-side. This must be validated on a physical device after build.

## Telegram source

The official Telegram Android source remains pinned as a Git submodule. Its client is built around Telegram's own MTProto backend and is not a drop-in Supabase client or Compose UI library. Reuse its UI/interaction components selectively where their dependencies can be isolated, retain GPL notices/source obligations, and keep Rozhinagram branding and service identity. Do not connect this application to Telegram's production services.

## Build

Open `telegram-port/` in Android Studio or run:

```bash
gradle :rozhinagram-app:assembleDebug
```

The resulting APK uses the experimental application ID, so it can be installed without replacing the production Rozhinagram app. The CI build is a compile/test gate; final readiness still requires sign-in and two-device messaging tests against the live Supabase project, plus Pushy background-delivery testing.

## Direct Telegram source reuse

The shared main app source now includes the actual upstream Telegram Android `ButtonBounce.java` and `CubicBezierInterpolator.java` classes at the pinned revision. They are used by the main ActionBar menu/search/compose controls through `TelegramBounceIconButton.kt`. This is direct animation source reuse; it does not add MTProto, Telegram account login or Telegram server access. Supabase Auth/Postgres/Realtime/Storage and Pushy remain the app's service boundary.
## Native Telegram-style dialogs list

The main Chats tab now uses an AndroidX RecyclerView/ListAdapter/DiffUtil pipeline with ComposeView holders. Dialog entries are mapped from the existing Supabase `ConversationItem` model; folders, stories, unread/selection state and click callbacks remain owned by Rozhinagram. A focused adaptation of Telegram's `RecyclerItemsEnterAnimator` supplies staggered row entrance motion. No Telegram backend, account, MTProto or TLRPC dependency was added.
## Native dialog-cell implementation

Conversation rows are rendered by native Android `TelegramDialogCellView` instances in the RecyclerView adapter. The cell uses the existing Coil singleton for avatars and existing `MessageStatusStore` for live delivery ticks. It accepts only Supabase-backed `ConversationItem` data. Telegram's full `DialogCell.java` was reviewed but not copied because its internal dependencies require Telegram's own session/network/model runtime.