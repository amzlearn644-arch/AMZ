# Rozhinagram experimental Android shell — TGPORT-7K29

This folder is a standalone Android Studio project for the isolated Telegram-port experiment.

- Display name: Rozhinagram
- Application ID: `com.rozhinagram.experimental.tgport` (separate from production)
- Min SDK: 24; compile/target SDK: 36
- UI: Kotlin + Jetpack Compose, Persian RTL prototype
- Data: encrypted app-private local demo persistence; optional isolated PostgreSQL-backed account and direct-chat API
- Network: configurable isolated API for registration/login, username search, direct-chat creation, message history, sending, read receipts and reply references
- No Firebase, Pushy, Supabase, Telegram API or production credentials are included.

Open this folder directly in Android Studio. The project uses AGP 8.13.2 and Kotlin 2.2.21.
A local Android SDK with API 36 and a compatible Gradle runtime are required.

The first screen is an experimental UI shell for app identity, navigation, message bubbles and direct messaging. In local mock mode, demo accounts and chat history are persisted in app-private AES-GCM encrypted storage (Android Keystore), but remain device-local. When the isolated API URL is configured, accounts and direct chats/messages are stored on the separate backend and synchronized by short-interval polling. Reply references are stored and validated by the backend.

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

Important: the isolated API currently supports authentication, direct chats, username search, text messages, read markers and reply references. Media uploads and Pushy notifications are not connected yet. Use a dedicated test deployment and database; never configure the production app's API or Supabase URL here.
