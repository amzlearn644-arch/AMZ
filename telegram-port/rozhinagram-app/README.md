# Rozhinagram experimental Android shell — TGPORT-7K29

This folder is a standalone Android Studio project for the isolated Telegram-port experiment.

- Display name: Rozhinagram
- Application ID: `com.rozhinagram.experimental.tgport` (separate from production)
- Min SDK: 24; compile/target SDK: 36
- UI: Kotlin + Jetpack Compose, Persian RTL prototype
- Data: encrypted app-private local demo persistence; optional isolated PostgreSQL-backed account and direct-chat API
- Network: configurable isolated API for registration/login, username search, direct-chat creation, message history, sending, read receipts and reply references
- Push notifications use Pushy (not Firebase); the app ID is configurable and the Pushy secret remains backend-only. No Supabase, Telegram API or production credentials are included.

Open this folder directly in Android Studio. The project uses AGP 8.13.2 and Kotlin 2.2.21.
A local Android SDK with API 36 and a compatible Gradle runtime are required.

The first screen is an experimental UI shell for app identity, navigation, message bubbles and direct messaging. In local mock mode, demo accounts and chat history are persisted in app-private AES-GCM encrypted storage (Android Keystore), but remain device-local. When the isolated API URL is configured, accounts and direct chats/messages are stored on the separate backend and synchronized by short-interval polling. Reply references are stored and validated by the backend.

## Isolated authentication API

The Android shell can use the standalone API in `../backend` for registration and login. It remains in local mock mode unless a base URL is explicitly configured.

For a local Gradle build, add this property to `telegram-port/gradle.properties` (do not commit real production URLs or secrets):

```properties
ROZHINAGRAM_API_BASE_URL=https://your-isolated-auth-host.example
ROZHINAGRAM_PUSHY_APP_ID=your-pushy-app-id
```

The app accepts HTTPS URLs; plain HTTP is allowed only for Android emulator localhost development (`10.0.2.2`) or localhost. The app stores access/refresh tokens encrypted with an Android Keystore AES-GCM key. The server must be deployed with its own isolated PostgreSQL database before this option can work.

Build with:
```bash
gradle :rozhinagram-app:assembleDebug
```

Pushy setup: set `ROZHINAGRAM_PUSHY_APP_ID` only if the dashboard app ID differs from this experimental package name. Set `PUSHY_SECRET_API_KEY` only in the isolated backend environment; never place it in Android or source control. Run `npm run migrate` to create the device-token/presence table. The app requests notification permission once after sign-in when the backend confirms Pushy is configured; Settings provides a retry/enable action. Notifications support inline reply and mark-as-read actions. The app reports its active chat to the backend; the backend skips Pushy delivery to devices currently viewing that chat, and the receiver has a local suppression check as a second guard. Android Pushy data payloads are rendered locally by the app.

Important: the isolated API supports authentication, direct chats, username search, text messages, read markers, replies and Pushy device delivery. Media uploads, groups and channels are not implemented yet. Use a dedicated test deployment and database; never configure the production app's API or Supabase URL here.
