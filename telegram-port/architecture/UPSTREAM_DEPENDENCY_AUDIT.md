# TGPORT-7K29 — upstream dependency audit

Pinned upstream: TelegramMessenger/Telegram-Android at
`4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.

## Confirmed build coupling

- `TMessagesProj` is an Android **library** module using Telegram's custom
  `org.telegram.build-plugin`, not a standalone UI artifact.
- Its Android configuration targets SDK 36 and NDK `27.2.12479018`,
  invokes external CMake `3.22.1`, and builds native targets
  `tmessages.49` and `twidget`.
- The library includes Firebase Messaging and Firebase PNV dependencies.
  The app module also applies Google's `google-services` Gradle plugin.
- The upstream README asks builders to configure Firebase files, Telegram
  BuildVars, and signing material. Those upstream dummy credentials/configs
  must never be copied into Rozhinagram.
- `ChatActivity` and `DialogsActivity` extend Telegram's `BaseFragment`
  and directly import Telegram controllers, TL/MTProto types, storage,
  notification infrastructure, and many custom view classes.
- `NotificationsController` is built around Telegram `MessageObject`,
  `TLRPC`, account controllers, and Telegram notification state. It is not
  a suitable Pushy implementation for Rozhinagram.

## Consequences for the port

1. Do not add `TMessagesProj` as a dependency of a clean app shell yet.
2. Do not apply Firebase plugins or copy Firebase configuration into the
   Rozhinagram app. Push delivery remains a future Pushy adapter.
3. Extract smaller presentation components only after tracing their complete
   dependencies; prefer data-driven views over importing full Activities.
4. Keep the local mock repository as the only data provider in this phase.
5. Before a full upstream build, obtain the exact required NDK/CMake versions
   and recursively initialize the nested submodules. The user's previously
   recorded NDK/CMake versions differ from the pinned upstream requirements.

## Current implementation boundary

`LocalMockRepositories` implements the provider-neutral domain contracts
with volatile in-memory sample data. It makes no network calls. Channel sends,
media transfer, and Pushy registration deliberately return a clear
unsupported result rather than pretending to work.

No APK build or Android device test has been run by this commit.

## Leaf-cell trace (pinned upstream)

The following leaf candidates were inspected directly at the pinned commit:

- `ChatLoadingCell`: still depends on Telegram `AndroidUtilities`, `Theme`,
  `Theme.ResourcesProvider`, `LayoutHelper`, and `RadialProgressView`.
  It is visually small but not independent; reimplementing its simple loading
  affordance in Compose is cheaper and safer than importing the Telegram class.
- `ChatActionCell`: imports a very broad set of Telegram controllers, TL types,
  media/image infrastructure, theme and animation classes. It is not a viable
  first extraction target.
- `ChatMessageCell`: imports extensive account/controller, TL, media, custom
  rendering, emoji, payment, story and notification infrastructure. Reusing it
  directly would pull a large portion of the Telegram client into this app.
- `ChatAttachAlert`: similarly depends on Telegram media controllers,
  permissions, TL types, theme, custom bottom sheets and upload helpers.

### Porting decision

The current isolated Compose presentation layer is the safer first milestone:
port the observable interaction and visual language (chat list, message
bubbles, composer, RTL layout) against Rozhinagram domain models. Do not
pretend that the upstream Java cells have been transplanted. Continue tracing
smaller independent components (icons, vector assets where licensing permits,
simple decorations) before considering any Java view extraction.
