# Rozhinagram experimental Android shell — TGPORT-7K29

This folder is a standalone Android Studio project for the isolated Telegram-port experiment.

- Display name: Rozhinagram
- Application ID: `com.rozhinagram.experimental.tgport` (separate from production)
- Min SDK: 24; compile/target SDK: 36
- UI: Kotlin + Jetpack Compose, Persian RTL prototype
- Data: in-memory `LocalMockRepositories` only
- Network permissions and backend SDKs: intentionally absent
- No Firebase, Pushy, Supabase, Telegram API or production credentials are included.

Open this folder directly in Android Studio. The project uses AGP 8.13.2 and Kotlin 2.2.21.
A local Android SDK with API 36 and a compatible Gradle runtime are required.

The first screen is a small runnable UI shell to validate app identity, navigation,
message bubbles and local-only sending before deeper Telegram component extraction.
It is not a network messenger and its sample data is lost when the process is recreated.
