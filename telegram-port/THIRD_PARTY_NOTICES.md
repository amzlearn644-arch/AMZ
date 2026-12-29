# Third-party notices

## Telegram Android — adapted motion curves and message selection background

This project includes an adaptation of the cubic-bezier timing curves declared in
`TMessagesProj/src/main/java/org/telegram/ui/Components/Easings.java` from the official
Telegram Android source repository:

- Project: https://github.com/TelegramMessenger/Telegram-Android
- Pinned source commit: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- Adapted files:
  - `android-messenger/app/src/main/java/com/amz/messenger/TelegramEasings.kt`
  - `android-messenger/app/src/main/java/com/amz/messenger/TelegramMessageSelection.kt`
  - `android-messenger/app/src/main/java/com/amz/messenger/TelegramMessageBubbleShape.kt`
- Upstream components:
  - `TMessagesProj/src/main/java/org/telegram/ui/Components/Easings.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Components/MessageBackgroundDrawable.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/MessageDrawable.java`
- Upstream license: GNU General Public License version 2 or later (GPL-2.0-or-later)
- Full upstream license text: `vendor/Telegram-Android/LICENSE`

The adapted motion curves are exposed through Jetpack Compose's `Easing` API.
Telegram's message-selection circular reveal (240 ms, center-origin fallback, and
EASE_OUT_QUINT interpolation) is adapted to a Compose drawing modifier and used by
Rozhinagram's message bubbles. The grouped-message bubble path from Telegram's
`MessageDrawable` is also adapted to Compose: it uses asymmetric outer/inner corner
radii and a curved tail on the last text bubble in a group. Media bubbles intentionally
omit the tail. Telegram's theme shaders, cached NinePatch backgrounds, shadows,
partial-cell clipping and View-specific lifecycle are not ported. The original Android Drawable depends on Telegram's
View lifecycle; the Compose adaptation preserves its visual selection behavior without
importing the MTProto client. No Telegram network protocol, Telegram API credentials,
Telegram server integration, or Telegram branding is included. Rozhinagram remains an
independent application and backend.

The official upstream README requests that applications using its source obtain their
own API ID if connecting to Telegram's platform, avoid using the Telegram name and
standard logo, protect user data, and publish source code to comply with the applicable
licenses. Rozhinagram does not connect to Telegram's platform.

See also `vendor/Telegram-Android/README.md` and `vendor/Telegram-Android/LICENSE`.
