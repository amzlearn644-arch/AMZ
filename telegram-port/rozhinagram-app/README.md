# Rozhinagram experimental Android shell — TGPORT-7K29

This folder is a standalone Android Studio project for the isolated Telegram-port experiment.

- Display name: Rozhinagram
- Application ID: `com.rozhinagram.experimental.tgport` (separate from production)
- Min SDK: 24; compile/target SDK: 36
- UI: Kotlin + Jetpack Compose, Persian RTL prototype
- Data: `LocalMockRepositories` with app-private local persistence for demo accounts and text chats
- Network: configurable connection to the isolated authentication API only; chat data remains local and device-bound
- No Firebase, Pushy, Supabase, Telegram API or production credentials are included.

Open this folder directly in Android Studio. The project uses AGP 8.13.2 and Kotlin 2.2.21.
A local Android SDK with API 36 and a compatible Gradle runtime are required.

The first screen is a small runnable UI shell to validate app identity, navigation,
message bubbles and local-only sending before deeper Telegram component extraction.
It is not a network messenger. Local demo accounts (password hashes) and chat/message history are persisted in app-private AES-GCM encrypted local storage (Android Keystore) across process restarts; they are not synchronized to another device or another installation.

## Isolated authentication API

The Android shell can use the standalone API in `../backend` for registration and login. It remains in local mock mode unless a base URL is explicitly configured.

For a local Gradle build, add this property to `telegram-port/gradle.properties` (do not commit real production URLs or secrets):

```properties
ROZHINAGRAM_API_BASE_URL=https://your-isolated-auth-host.example
```

The app accepts HTTPS URLs; plain HTTP is allowed only for Android emulator localhost development (`10.0.2.2`) or localhost. The app stores access/refresh tokens encrypted with an Android Keystore AES-GCM key. The server must be deployed with its own isolated PostgreSQL database before this option can work.

Build with:
```bash
gradle :rozhinagram-app:assembleDebug
```

Important: enabling this URL changes only authentication. Chat list, messages, contacts, media and push notifications remain local/disabled and are not synchronized with a server yet. Never configure the production app's API or Supabase URL here.
