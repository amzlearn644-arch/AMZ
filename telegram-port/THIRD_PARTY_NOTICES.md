# Third-party notices

## Telegram Android — selected motion curves

This project includes an adaptation of the cubic-bezier timing curves declared in
`TMessagesProj/src/main/java/org/telegram/ui/Components/Easings.java` from the official
Telegram Android source repository:

- Project: https://github.com/TelegramMessenger/Telegram-Android
- Pinned source commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Adapted file: `android-messenger/app/src/main/java/com/amz/messenger/TelegramEasings.kt`
- Upstream license: GNU General Public License version 2 or later (GPL-2.0-or-later)
- Full upstream license text: `vendor/Telegram-Android/LICENSE`

The adapted curves are exposed through Jetpack Compose's `Easing` API. No Telegram
network protocol, Telegram API credentials, Telegram server integration, or Telegram
branding is included. Rozhinagram remains an independent application and backend.

The official upstream README requests that applications using its source obtain their
own API ID if connecting to Telegram's platform, avoid using the Telegram name and
standard logo, protect user data, and publish source code to comply with the applicable
licenses. Rozhinagram does not connect to Telegram's platform.

See also `vendor/Telegram-Android/README.md` and `vendor/Telegram-Android/LICENSE`.
