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

## Telegram audio seek bar

The experimental Android client now includes a focused adaptation of the drawing
and touch-interaction portion of Telegram Android's
`TMessagesProj/src/main/java/org/telegram/ui/Components/SeekBar.java`.

- Adapted file: `android-messenger/app/src/main/java/com/amz/messenger/TelegramSeekBarView.java`
- Pinned upstream revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- The adaptation retains Telegram's custom rounded progress track, buffered track,
  thumb sizing/hit area, drag handling, and animated thumb radius.
- Telegram-only timestamp/caption parsing, message-model integration, and helper
  dependencies were intentionally excluded. Playback remains connected to
  Rozhinagram's existing AndroidX Media3 ExoPlayer instance.
- This is a partial component port/adaptation, not the complete upstream SeekBar
  class. The upstream project is GPL-2.0-or-later; preserve this notice and the
  corresponding source/license when distributing modified binaries.

## Telegram audio waveform seek bar

The experimental client includes a focused adaptation of the drawing and touch
interaction model from Telegram Android's
`TMessagesProj/src/main/java/org/telegram/ui/Components/SeekBarWaveform.java`.

- Adapted file: `android-messenger/app/src/main/java/com/amz/messenger/TelegramWaveformSeekBarView.java`
- The rounded vertical-bar waveform, played/unplayed coloring, progress interaction,
  and drag-to-seek behavior are adapted to a standalone Android View.
- The current implementation also follows Telegram's width-dependent sampling rhythm:
  it recalculates the visible bar count at approximately 3dp per bar, maps the stored
  5-bit amplitude samples to that width, and uses the upstream 7dp half-height scale.
  This keeps the waveform proportions consistent across different bubble widths.
- Telegram's `MessageObject`, `MediaController`, `Theme`, animation, and message-cell
  dependencies are not imported. Playback remains on Rozhinagram's Media3 player.
- Rozhinagram samples real microphone peak amplitude from `MediaRecorder` while a
  voice message is recorded, stores 64 compact 5-bit samples in the message's
  nullable `audio_waveform` column, and restores them through the existing upload
  worker and message repository. Existing messages and non-recorded audio files
  without waveform metadata continue to use the ordinary Telegram-adapted seek bar.
- This is a focused adaptation of selected behavior, not a complete port of
  Telegram's original class. The upstream source revision is pinned to
  `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`. The upstream project is
  GPL-2.0-or-later; retain this notice and the corresponding source/license when
  distributing modified binaries.

## Shared voice playback behavior

- Rozhinagram now routes all inline voice-message cells through
  `com.amz.messenger.media.MessengerAudioPlayback`, a single AndroidX Media3
  player for the app process.
- This reproduces the single-active-voice interaction expected from Telegram's
  media-controller architecture: starting another voice message replaces the
  current item instead of allowing multiple message rows to play independently.
- This coordinator is an original Rozhinagram implementation of the interaction
  pattern; Telegram's `MediaController` source is not copied. It keeps the
  existing Supabase Storage URLs and does not add Telegram networking.

## Telegram settings cells — Compose adaptations

The settings presentation layer includes focused Compose adaptations of the official
Telegram Android settings-cell components at pinned revision
`4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`:

- `TMessagesProj/src/main/java/org/telegram/ui/Cells/TextSettingsCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/TextCheckCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/TextDetailSettingsCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/HeaderCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/ShadowSectionCell.java`
- `TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/PrivacySettingsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/NotificationsSettingsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/DataSettingsActivity.java`
- `TMessagesProj/src/main/java/org/telegram/ui/ThemeActivity.java`

Rozhinagram implementation:
`android-messenger/app/src/main/java/com/amz/messenger/TelegramSettingsComponents.kt`

Integrated screens:
- Main settings list and category headers in `HomeScreen.kt`
- Privacy/security settings and visibility choices in `HomeScreen.kt`
- Notification preferences in `NotificationPreferencesDialog.kt`
- Active-device/session list in `DeviceManagementDialog.kt`
- Theme/accent/wallpaper/message-font screen in `ChatAppearanceSettings.kt`
- Full-screen settings action bar in `SettingsPages.kt`

This is a Compose adaptation of the upstream cell layout and interaction patterns,
not a binary or source-level import of Telegram's complete Activities. Telegram's
settings Activities depend on `BaseFragment`, `MessagesController`, `TLRPC`,
Telegram account preferences, and the Telegram notification/session services.
Those dependencies are intentionally replaced by existing Rozhinagram callbacks,
local preferences and Supabase repository operations. The existing Rozhinagram
account flow, Pushy delivery, Persian/English strings and persisted setting keys
remain the source of truth.

The adaptations are derived from GPL-2.0-or-later components. Keep this notice and
the upstream LICENSE with distributed source and binaries, and meet the applicable
GPL corresponding-source requirements.

## Telegram dialog list cell and chat header avatar

- Adapted files:
  - `android-messenger/app/src/main/java/com/amz/messenger/TelegramDialogCell.kt`
  - `android-messenger/app/src/main/java/com/amz/messenger/TelegramChatHeaderAvatar.kt`
- Upstream references:
  - `TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java`
  - Telegram Android `ChatActivity` chat avatar/status presentation
- Pinned source revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- The Compose dialog cell adapts the flat row geometry, avatar/title/preview hierarchy,
  timestamp and unread badge placement, muted/verified indicators and outgoing
  delivery ticks. It is not a line-for-line port of Telegram's full DialogCell.
- The chat header avatar adds a privacy-gated online indicator using Rozhinagram's
  existing Supabase presence state. No Telegram presence/account API is included.
- Conversation data, unread state, avatar loading, navigation and selection remain
  connected to Rozhinagram's own repositories and UI state.
- Preserve the upstream GPL-2.0-or-later license and this attribution when
  distributing modified binaries and corresponding source.

## Telegram chat message sender label

- Adapted behavior: incoming group message sender-name label at the start of each
  sender group, in `android-messenger/app/src/main/java/com/amz/messenger/ChatScreen.kt`.
- Upstream reference: `TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java`
  at pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- The label is rendered by Rozhinagram Compose and its name is resolved in one
  batched call through the existing Supabase `ChatRepository.getMembers`.
  No Telegram message models, account controller or network stack is used.
- This is a focused behavior adaptation, not a port of the complete Telegram
  ChatMessageCell. Preserve the upstream GPL-2.0-or-later notice and source/license.

## Telegram group sender avatar treatment

- Adapted in `android-messenger/app/src/main/java/com/amz/messenger/ChatScreen.kt`
  alongside the sender-name treatment.
- Upstream reference: Telegram Android
  `TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java`,
  pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- Incoming group message clusters may display the sender avatar next to the last
  bubble in the cluster. Avatar URLs are shown only when the existing profile
  visibility setting is `everyone`; otherwise the existing initial avatar is
  rendered. This is a focused Compose adaptation, not a complete ChatMessageCell
  port. Preserve GPL-2.0-or-later notices and source obligations.


## Telegram root container — application shell foundation

- Rozhinagram file:
  `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramRootContainer.java`
- Upstream source:
  `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/DrawerLayoutContainer.java`
- Pinned Telegram Android revision:
  `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
- This is a derivative adaptation of the native root container's child measurement/layout, layout-request guard, system-bar/IME inset forwarding, and internal navigation-bar paint holder.
- Telegram-specific `ActionBarLayout`, `INavigationLayout`, `AndroidUtilities`, `BuildVars`, and `FileLog` dependencies were removed and replaced with AndroidX/core APIs and the app's Compose host.
- The class does not implement Telegram's drawer gestures, fragment navigation stack, account lifecycle, or controller behavior. Those remain separate migration tasks.
- Original copyright attribution is retained in the source file. The adaptation is GPL-2.0-or-later; retain the corresponding source and license and meet the applicable GPL source-distribution requirements.


## Telegram ActionBar and navigation stack adaptations

- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramActionBar.kt`
  - Adapted from `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java`.
  - Retains the fixed-height toolbar and leading/title/trailing content-slot structure. The original fragment, Theme, AndroidUtilities, and account dependencies are not imported.
- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramNavigationStack.kt`
  - Adapted from `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBarLayout.java`.
  - Retains route-stack push/pop/root semantics and saveable route history. Telegram BaseFragment, TLRPC, MessagesController, and account/session dependencies are not imported.
- Both adaptations use pinned Telegram Android revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`, retain original upstream attribution in source headers, and are licensed under GPL-2.0-or-later. Preserve the corresponding source and license and satisfy GPL distribution requirements.
- The navigation stack stores only Rozhinagram route keys; Supabase repositories remain the data source. The currently integrated drawer gesture implementation remains AndroidX Material 3 ModalNavigationDrawer and is not claimed as a direct Telegram source port.


## Telegram drawer layout adaptation

- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramDrawerLayout.kt`
  - Adapted from the drawer interaction/layout role of `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/DrawerLayoutContainer.java`.
  - Uses an under-content drawer, edge-swipe open, horizontal drag close/open, scrim dismissal, and RTL-aware translation. It uses Compose DrawerState and does not import Telegram controllers, fragments, account/session, or networking code.
  - Upstream revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`; Copyright Nikolai Kudashov, 2013-2018; GNU GPL v. 2 or later.
  - Preserve this attribution and the corresponding source/license when distributing derived binaries/source.


## Telegram authentication and profile presentation adaptations

- `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramAuthComponents.kt`
  - Adapted from presentation patterns in Telegram Android `LoginActivity.java`, `ProfileActivity.java`, and `Components/EditTextBoldCursor.java`.
  - Provides reusable auth header, section title, input, primary action, and profile identity header. Telegram authentication/session/network flows are not included.
- Upstream: Telegram Android revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`; Copyright Nikolai Kudashov, 2013-2018; GNU GPL v. 2 or later.
- The adaptation is connected to Rozhinagram's existing Supabase Auth and ChatRepository; no Telegram phone/SMS/OTP, MTProto, TLRPC, or Firebase code is imported. Preserve this attribution and satisfy GPL source/license obligations for distributions containing these derived components.


## Telegram people search and contact-row presentation

- Rozhinagram files: `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramPeopleComponents.kt` and `TelegramPeopleSearchRules.kt`.
- Upstream references: `TMessagesProj/src/main/java/org/telegram/ui/ContactsActivity.java`, `Adapters/ContactsAdapter.java`, and `Cells/UserCell.java` at pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- The Compose adaptation reuses the people-search/list hierarchy and user-row presentation patterns. It does not copy Telegram's `ContactsController`, `TLRPC`, account state, MTProto search, or phonebook storage.
- Rozhinagram `Profile` models, `ChatRepository.searchUsers`, existing profile-visibility rules, and Supabase remain authoritative. Preserve GPL-2.0-or-later attribution and source/license obligations for this derivative presentation.



## Telegram chat timeline integration (Phase 4)

- Upstream project: Telegram Android, pinned commit `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- Reviewed upstream sources: `TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java`, `Cells/ChatMessageCell.java`, `Cells/ChatUnreadCell.java`, and `Components/ChatActivityEnterView.java`.
- Rozhinagram adaptation files: `TelegramChatRecyclerHost.kt`, `TelegramChatSurfaceView.kt`, `RozhinagramTelegramChatGateway.kt`, `TelegramChatPortMapper.kt`, and `TelegramChatPortContract.kt`.
- `TelegramChatRecyclerHost.kt` adapts Telegram's RecyclerView timeline lifecycle, list virtualization, scroll anchoring and message-list composition. It hosts the existing Rozhinagram `MessengerMessageBubble` renderer inside ComposeView rows; the bubble renderer itself is not claimed as copied Telegram code.
- `TelegramChatSurfaceView.kt` remains a native View shell prototype for header/composer/message-cell interaction patterns; the primary production timeline is the integrated RecyclerView host described above.
- The gateway maps only Rozhinagram domain models and routes core send/edit/delete/reaction/read/typing operations to the existing `ChatRepository`. The injected message Flow is sourced from ChatScreen state already reconciled by encrypted cache and Supabase Realtime.
- No Telegram `MessageObject`, `TLRPC`, `MessagesController`, account/session, MTProto, Telegram CDN, or Firebase code is included.
- Derivative presentation work remains under GPL-2.0-or-later. Preserve upstream copyright attribution, license and corresponding source when distributing derived components.

## Telegram media and attachment interaction patterns (Phase 5)

- Upstream project: Telegram Android, pinned commit `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- Reviewed upstream sources: `TMessagesProj/src/main/java/org/telegram/ui/PhotoViewer.java`, `Components/ChatAttachAlert.java`, `Components/ChatAttachAlertPhotoLayout.java`, `TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java`, and `ui/Cells/ChatMessageCell.java`.
- Rozhinagram adaptation files: `TelegramMediaPortContract.kt`, `TelegramMediaPortMapper.kt`, `RozhinagramTelegramMediaGateway.kt`, and the integrations in `ChatScreen.kt` and `AttachmentTransfersDialog.kt`.
- The current implementation adapts media-kind classification, transfer-state presentation, waveform bounds, upload queue controls and shared playback coordination. It delegates to Rozhinagram's `AttachmentTransferStore`, `AttachmentUploadWorker`, `ChatRepository.uploadAttachment`, Supabase Storage and `MessengerAudioPlayback`/Media3.
- `MessengerMediaViewer.kt`, `VoiceRecorder.kt`, `AttachmentTransferStore.kt` and `AttachmentUploadWorker.kt` are existing Rozhinagram implementations; Telegram is the interaction reference, not their code origin.
- No Telegram `FileLoader`, CDN, encrypted media key/session, account state, MTProto or Telegram download service is imported. Keep the existing Supabase authorization and Storage access controls authoritative.
- Preserve GPL-2.0-or-later notices for Telegram-derived UI/interaction adaptations and make the corresponding source/license available with distributions.


## Telegram media attachment sheet adaptation — Phase 5

- Rozhinagram file: android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramAttachmentSheet.kt.
- Upstream references: TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlert.java and ChatAttachAlertPhotoLayout.java, Telegram Android revision 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
- This Compose sheet adapts the attachment-action grid and selection entry points. Android Photo Picker and Storage Access Framework callbacks replace Telegram's media controller, camera pipeline and FileLoader. No broad storage permission or Telegram backend was introduced.
- Preserve the upstream GPL-2.0-or-later attribution and corresponding-source/license obligations.

## Telegram group/channel member row adaptation — Phase 6

- Rozhinagram files: android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramConversationComponents.kt and TelegramConversationRules.kt.
- Upstream references: TMessagesProj/src/main/java/org/telegram/ui/ChatUsersActivity.java and TMessagesProj/src/main/java/org/telegram/ui/Cells/ManageChatUserCell.java, pinned revision 4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7.
- The adaptation reuses Telegram's member-list row hierarchy, avatar/name/subtitle layout and role/action presentation. It is connected to Rozhinagram Profile/MemberRow and existing Supabase repository callbacks; the helper rules only control UI affordances and do not replace server authorization.
- Telegram's BaseFragment, MessagesController, TLRPC, account/session and MTProto member-management stack are not imported.
- Preserve GPL-2.0-or-later attribution and corresponding source/license obligations for derivative distribution.


## Telegram appearance/theme interaction adaptation — Phase 7

- Rozhinagram file: `android-messenger/app/src/main/java/com/amz/messenger/MessengerAppearancePage.kt`.
- Upstream source: `TMessagesProj/src/main/java/org/telegram/ui/ThemeActivity.java`, Telegram Android pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- The Compose page adapts the theme-choice, accent-palette selection and live-preview interaction patterns. It uses Rozhinagram's `AMZThemeState`, `MessengerChatStyleState`, MaterialTheme and local SharedPreferences; Telegram Theme/ThemeDescription, account/session and storage internals are not imported.
- Existing `TelegramSettingsComponents.kt` cells are reused; the new page does not introduce Telegram account, network or MTProto dependencies.
- Preserve GPL-2.0-or-later attribution, upstream LICENSE and corresponding-source obligations for derivative distribution.


## Telegram privacy settings presentation review — Phase 7

- Upstream source reviewed: `TMessagesProj/src/main/java/org/telegram/ui/PrivacySettingsActivity.java`, Telegram Android pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.
- Rozhinagram privacy settings use the existing Compose adaptations in `TelegramSettingsComponents.kt` (section headers, settings cells, switch rows, divider spacing and RTL-aware layout) inside `MessengerPrivacySettingsDialog`.
- Telegram ContactsController, TLRPC privacy rules, MTProto requests and account/session state were not imported. Actual visibility, typing, search and read-receipt semantics are defined by Rozhinagram's Supabase migrations and tested by `TelegramPrivacyRulesTest.kt`.
- Preserve GPL-2.0-or-later notices for the existing adapted presentation components; do not attribute Supabase privacy policy code to Telegram.


## App lock localized input handling — Phase 7

- Rozhinagram files: `AppLockPinRules.kt`, `AppLockStore.kt`, `AppLockGate.kt`, and `AppLockSettingsDialog.kt`.
- This is a Rozhinagram-specific input-compatibility/security fix, not copied from Telegram. It normalizes Persian and Arabic-Indic digits before applying the existing salted PBKDF2-HMAC-SHA256 storage and constant-time verification.
- No Telegram passcode/session storage implementation is imported; Telegram account, keychain and passcode internals remain excluded.


## Notifications subsystem source review — Phase 8

- Reviewed Telegram Android pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`:
  - `TMessagesProj/src/main/java/org/telegram/messenger/NotificationsController.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/NotificationsSettingsActivity.java`
- These classes are deeply coupled to Telegram's account/session model, TLRPC, NotificationCenter, ConnectionsManager, LocaleController and Telegram server settings. They are not copied wholesale into Rozhinagram because that would import the wrong account/network backend.
- Their notification grouping, per-chat mute/priority, privacy/visibility, action and settings patterns are being mapped onto the existing Pushy + Supabase pipeline. No Telegram push token, Telegram server API or Telegram account state is used.
- Original Rozhinagram files in this first slice: `ic_notification_rozhinagram.xml`, `PushReceiver.kt`, and `NotificationActionReceiver.kt`. The icon and cancellation behavior are Rozhinagram-specific changes; no Telegram source is claimed for them.
- Preserve the existing GPL-2.0-or-later obligations for separately adapted Telegram-derived UI components elsewhere in this project.


## Telegram main dialogs shell — Phase 8 / UI fidelity work

- Upstream reviewed at pinned commit `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`:
  - `TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/ActionBar.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Adapters/DialogsAdapter.java`
- Adapted shell file: `android-messenger/app/src/main/java/com/amz/messenger/HomeScreen.kt`. The current change follows Telegram's dialogs ActionBar/drawer-first composition and search/compose affordances. It does not copy the full upstream Activity.
- The upstream DialogsActivity/DialogCell/DialogsAdapter are not copied wholesale because their dependencies include Telegram account/session controllers, TLRPC, MessageObject, Theme, ImageReceiver, Stories and other Telegram-only infrastructure. Importing those blindly would violate the intended Supabase backend boundary.
- Existing `TelegramDialogCell.kt` remains a focused visual adaptation, not a source copy. A later coherent port must either bring a minimal dependency slice with source attribution or document exactly which visual/interaction logic is adapted.
- This adaptation is derived from GPL-2.0-or-later source; preserve the full license and attribution obligations for distribution.


## Dialog list fidelity review — Telegram Android

- Reviewed upstream files at `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`:
  - `TMessagesProj/src/main/java/org/telegram/ui/DialogsActivity.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java`
  - `TMessagesProj/src/main/java/org/telegram/ui/Adapters/DialogsAdapter.java`
- Current changed file: `android-messenger/app/src/main/java/com/amz/messenger/TelegramDialogCell.kt`.
- The 70dp default row height, avatar/text offsets and related geometry are adapted from Telegram's `DialogCell`. This file remains a clean Compose adaptation, not copied upstream source.
- The full upstream `DialogCell.java` is not imported because it requires Telegram's controller, TLRPC, ImageReceiver, Theme, NotificationCenter and stories stack. Any future direct import must bring a coherent dependency cluster or isolate the exact presentation dependencies; do not claim a full class port for this adaptation.


## Final backend boundary clarification

The product does **not** use Telegram's servers, Telegram API credentials, Telegram accounts, MTProto or TLRPC at runtime. The owner explicitly requires the existing Supabase backend to remain because users need the current independent Rozhinagram accounts and data. Telegram Android source is the client/UI/interaction reference and source base; Supabase repositories/adapters replace Telegram's account and network boundaries. Pushy remains the notification transport. Preserve GPL-2.0-or-later obligations for all derived source.

## Direct Telegram Android source imports — 2027-01-01

Project: `https://github.com/TelegramMessenger/Telegram-Android`
 Pinned revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
License: GNU GPL v. 2 or later (GPL-2.0-or-later).

The following upstream Java source files were imported into the main Rozhinagram app source tree, retaining their original `org.telegram.ui.Components` package:
- `TMessagesProj/src/main/java/org/telegram/ui/Components/ButtonBounce.java` → `android-messenger/app/src/main/java/org/telegram/ui/Components/ButtonBounce.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java` → `android-messenger/app/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java`

Their use is wired through `com.amz.messenger.telegramport.TelegramBounceIconButton`, which hosts a native Android View and applies the upstream press/release/bounce behavior to the main ActionBar menu, search and compose actions. The wrapper and vector resources are Rozhinagram integration code, not upstream Telegram source.

The two imported classes are presentation/animation-only and do not access Telegram accounts, MTProto, TLRPC or Telegram servers. Preserve the upstream GPL license and source notices when redistributing the application and corresponding source.
## Telegram dialogs list animation adaptation — 2027-01-01

Project: https://github.com/TelegramMessenger/Telegram-Android
 Pinned revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
License: GNU GPL v. 2 or later (GPL-2.0-or-later).

Adapted source:
- Upstream: `TMessagesProj/src/main/java/org/telegram/ui/Components/RecyclerItemsEnterAnimator.java`
- Rozhinagram: `android-messenger/app/src/main/java/com/amz/messenger/telegramport/TelegramRecyclerItemsEnterAnimator.kt`

The adaptation preserves the visible-item alpha/stagger entrance behavior and uses the upstream `CubicBezierInterpolator` already imported into the app. Telegram's `RecyclerListView` and `FlickerLoadingView` dependencies were replaced by standard AndroidX `RecyclerView`; the implementation is therefore an adaptation, not an unmodified source copy.

The dialog list adapter and ComposeView bridge are Rozhinagram integration code informed by Telegram's `DialogsActivity`/`DialogsAdapter` architecture. They do not include Telegram account, MTProto, TLRPC or MessagesController code.
## DialogCell visual/interaction adaptation — 2027-01-01

Reference project: https://github.com/TelegramMessenger/Telegram-Android
 Pinned revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`
 Reference source: `TMessagesProj/src/main/java/org/telegram/ui/Cells/DialogCell.java` (GPL-2.0-or-later).

`TelegramDialogCellView.kt` is a Rozhinagram native Android View implementation informed by the upstream DialogCell's row hierarchy and layout metrics. It is not copied upstream source. The full upstream class was not imported because it depends on Telegram-only `TLRPC`, `MessagesController`, `ImageReceiver`, `Theme`, stories/reactions and account/session objects. This adaptation uses Rozhinagram `ConversationItem`, `MessageStatusStore`, Coil and existing Supabase media URLs instead. No Telegram backend or account/session dependency is added by this adaptation.


## Telegram EditTextBoldCursor — evaluated, not imported

The pinned upstream `EditTextBoldCursor.java` was reviewed as a candidate for the
message composer, but it is **not included in the current Rozhinagram runtime**.
It extends Telegram's `EditTextEffects` and depends on additional Telegram UI,
blur, editor, and theme classes that are not part of the app module's current
compatibility surface. A direct reference failed the Android compile gate and
was reverted. The current composer remains a standalone Android `EditText`
with Telegram-like sizing, multiline behavior, RTL handling and Rozhinagram
draft/send callbacks. Do not describe `EditTextBoldCursor` as ported unless its
full dependency chain is deliberately integrated and tested.
 
## Telegram MessageDrawable text-bubble geometry port

The Compose message bubble path in `TelegramMessageBubbleShape.kt` now follows
the text-bubble branch of Telegram Android's `MessageDrawable.generatePath(...)`
at pinned revision `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.

- Upstream: `TMessagesProj/src/main/java/org/telegram/ui/ActionBar/MessageDrawable.java`
- Adapted file: `android-messenger/app/src/main/java/com/amz/messenger/TelegramMessageBubbleShape.kt`
- Ported geometry: 2dp inset, 17dp default radius, 6dp connected-corner radius,
  8dp tail shoulder, Telegram's asymmetric tail arc, and separate incoming/outgoing
  paths. Media rows omit the text tail and retain full rounded corners.
- This is a geometry port, not the complete upstream Drawable. Telegram's wallpaper
  shaders, NinePatch cache, shadow rendering, animated gradient, blur integration,
  theme/resource provider and grouped-cell clipping are not included.
- The upstream source remains GPL-2.0-or-later; retain this notice and the
  Telegram Android license with distributed source/binaries.
