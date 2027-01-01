# Telegram-to-Rozhinagram Porting Matrix

Status: discovery baseline for TGPORT-7K29. This is not a claim that features have been ported.

## Reuse candidates

| Area | Upstream starting points | Initial decision |
|---|---|---|
| Conversation UI and message cells | `TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java`, `org/telegram/ui/Cells/` | Reuse/adapt UI after tracing dependencies; message rendering must consume Rozhinagram models, not TLObjects. |
| Dialog/chat list | `org/telegram/ui/DialogsActivity.java`, `org/telegram/ui/Cells/` | Reuse visual/interaction patterns; replace MessagesController data source. |
| Media loading and viewer | `org/telegram/messenger/FileLoader.java`, `org/telegram/ui/PhotoViewer.java`, media components | Keep visual layer candidates; replace Telegram file references and transfer services with a Rozhinagram media repository. |
| Localization and RTL | `org/telegram/messenger/LocaleController.java`, resources | Reuse localization concepts/resources selectively; verify Persian RTL independently. |
| Notifications | `org/telegram/messenger/NotificationsController.java` | Do not reuse Firebase/Telegram delivery path. Implement Pushy-owned notification adapter. |
| Sending and message state | `org/telegram/messenger/SendMessagesHelper.java`, `MessagesController.java` | Do not connect these directly to Supabase. Introduce repository/use-case boundary first. |
| Profiles, settings, themes | `org/telegram/ui/` and theme/resource packages | Reuse/adapt after separating account and preference persistence. |

## Upstream coupling discovered

- `TMessagesProj` is an Android library, not a standalone UI toolkit.
- Its Gradle build uses custom Telegram build plugins, native CMake targets, Android SDK 36, NDK 27.2.12479018 and CMake 3.22.1.
- The current upstream project includes Firebase Messaging and Firebase PNV dependencies in the core module.
- The app depends on additional included modules/submodules (Media3 fork, WebRTC, jlatexmath and native MTProto engine).
- Telegram message/controller APIs are based on TL/MTProto types and Telegram service assumptions.

## Hard boundaries

1. No Telegram API ID/hash, production endpoint, or Telegram account flow in Rozhinagram.
2. No production Supabase URL/key, migration, or data writes in this experiment.
3. No Firebase delivery in the Rozhinagram product path; Pushy is the intended provider.
4. App identity is Rozhinagram with a new experimental application ID; never use Telegram's app identity or standard logo.
5. Every reused GPL-covered component must retain notices and be included in the corresponding source-code compliance plan.

## Next engineering gates

- [ ] Clone with recursive submodules and verify every submodule is present.
- [ ] Establish whether upstream baseline builds with the installed Android toolchain; do not silently change SDK/NDK requirements.
- [ ] Trace the minimum view-to-controller dependency chain for ChatActivity and DialogsActivity.
- [ ] Define model mapping from Rozhinagram domain entities to presentation models.
- [ ] Create a standalone app shell with unique application ID and Rozhinagram label.
- [ ] Add fake repository implementations and UI preview/sample data.
- [ ] Replace notification delivery with Pushy adapter only after isolated backend credentials are approved.
- [ ] Add automated Persian RTL, message ordering, emoji placement and lifecycle tests.

## Build compatibility note

The upstream README at the pinned revision specifies Android Studio 2025.1.4, SDK 36 and NDK 27.2.12479018. The user's installed environment previously showed Android Studio JBR 21 and NDK 27.0.12077973, so an exact baseline build cannot be assumed. The required NDK/CMake components may need installation before a valid build test.

## Implemented focused ports on the TGPORT branch

The following are real client-side integrations, not mockups. They remain focused adaptations rather than wholesale imports of Telegram's View/controller stack.

| Upstream component | Rozhinagram implementation | Integration |
|---|---|---|
| `Easings.java` / `CubicBezierInterpolator.java` | `TelegramEasings.kt` | Compose animation timing |
| `MessageDrawable.java` | `TelegramMessageBubbleShape.kt` | Compose message bubble geometry |
| `MessageBackgroundDrawable.java` | `TelegramMessageSelection.kt` | Compose message selection reveal |
| `SeekBar.java` | `TelegramSeekBarView.java` | Media3 audio playback seek control |
| `SeekBarWaveform.java` | `TelegramWaveformSeekBarView.java` | Voice-message waveform and seek control |

The waveform view uses the upstream 5-bit sample range and width-dependent bar sampling. Rozhinagram's recorder captures microphone amplitude and stores up to 64 normalized samples in the existing message metadata; the view renders those samples at the available bubble width. The seek bar and waveform both drive the same Media3 player used by the message cell.

## Remaining port candidates

- [ ] Inspect and selectively port Telegram's avatar rendering primitives if they can be separated from Telegram theme/account models.
- [ ] Inspect media viewer transitions and thumbnail-to-fullscreen gestures; current Compose viewer is behaviorally inspired, not a direct PhotoViewer port.
- [ ] Inspect Telegram's voice-recording interaction states (hold-to-record, lock, cancel, waveform preview) and adapt only the interaction layer to Rozhinagram's existing recorder/upload pipeline.
- [ ] Review dialog-list cell interactions and chat header components for low-coupling reuse.
- [ ] Add regression coverage for waveform progress, RTL, message selection and media lifecycle before promoting the experiment.

Do not copy Telegram's `MessagesController`, `MediaController`, TLObjects, MTProto transport, Firebase notification stack, or Telegram account/session classes into the Supabase client.

## Dialog list and chat header work completed

The conversation list now uses `TelegramDialogCell.kt`, a focused Compose adaptation
of Telegram Android's `org.telegram.ui.Cells.DialogCell`. It replaces the prior
rounded-card row with Telegram-style flat list geometry, avatar sizing, title and
preview hierarchy, timestamp placement, unread badge, muted/verified indicators,
and outgoing delivery ticks. The existing `ConversationItem`, avatar loader,
`MessageStatusStore`, click/long-press selection, folder filtering, and unread
counts remain owned by Rozhinagram.

The chat header now uses `TelegramChatHeaderAvatar.kt`, a small Compose adaptation
of Telegram's chat avatar/status treatment. It displays the online dot only when
Rozhinagram's existing last-seen privacy rules permit it. The existing Supabase
presence source and privacy filtering remain unchanged.

Group message cells now show the sender's display name at the start of each incoming
sender group, using one batched read through Rozhinagram's existing
`ChatRepository.getMembers`. This adapts the sender-name treatment found in
Telegram's `ChatMessageCell` while keeping member/profile authorization and data
retrieval within the current Supabase repository. The rest of the message body,
reply, media, selection, delivery and deletion flows remain in the existing
Rozhinagram Compose implementation.

For incoming group message clusters, the last bubble in a sender's consecutive
message group can also display that sender's avatar beside the bubble. Avatar
URLs are used only when the member's existing `profilePhotoVisibility` is
`everyone`; otherwise the existing local initial-based avatar is shown. This
preserves the profile-photo visibility preference and does not introduce a new
data source or widen access to profile media.

These are focused UI adaptations, not imports of Telegram's complete
`DialogsActivity`, `ChatActivity`, `DialogCell`, or account/presence controllers.

## Settings and profile work completed

The settings workstream now has a reusable Compose cell layer adapted from the pinned
Telegram Android settings components. The complete Telegram Activities were not
copied because they are coupled to Telegram account/session APIs and MTProto models.

| Telegram upstream | Rozhinagram port | State |
|---|---|---|
| `SettingsActivity.java` | `TelegramSettingsComponents.kt` + settings list in `HomeScreen.kt` | UI structure adapted; existing app callbacks retained |
| `Cells/TextSettingsCell.java` | `TelegramSettingsCell` | title/value/subtitle row, 50–62dp cell sizing, inset divider and RTL-aware start/end layout |
| `Cells/TextCheckCell.java` | `TelegramSettingsSwitchCell` | setting toggle row with subtitle and divider |
| `Cells/HeaderCell.java` | `TelegramSettingsSection` | section header typography and spacing |
| `Cells/TextDetailSettingsCell.java` | `TelegramSettingsCell` | detail/subtitle row |
| `Cells/ShadowSectionCell.java` | section spacing and Material divider | Compose equivalent |
| `PrivacySettingsActivity.java` | privacy screen in `HomeScreen.kt` | existing Supabase privacy controls now use Telegram-style setting cells |
| `NotificationsSettingsActivity.java` | `NotificationPreferencesDialog.kt` | existing Pushy notification preferences now use Telegram-style setting cells |
| `DataSettingsActivity.java` | `SettingsPages.kt` / `MessengerDataStoragePage` | existing local encrypted cache management retained |
| `ThemeActivity.java` | `ChatAppearanceSettings.kt` | full-screen accent, wallpaper and font-size screen; Rozhinagram preferences retained |
| `ProfileActivity.java` | profile editor in `HomeScreen.kt` | existing Supabase profile editor retained; no Telegram account APIs imported |
| Telegram sessions/devices UI | `DeviceManagementDialog.kt` | existing device registration/revocation API retained, Telegram-style rows |

### Boundaries

- No Telegram phone-number login, Telegram account/session model or Telegram cloud
  preference storage was copied.
- Privacy rules continue to be saved with the Rozhinagram repository.
- Notification preferences continue to be saved through Rozhinagram and delivered
  by Pushy; no Telegram notification service or Firebase was added.
- Theme, language, accent, wallpaper and message font settings continue to use
  Rozhinagram's existing preference keys and state objects.
- Data/storage management remains scoped to Rozhinagram's encrypted local cache.
- GPL attribution and pinned upstream paths are recorded in
  `THIRD_PARTY_NOTICES.md`.

This completes the first settings presentation port. It does not claim that every
Telegram settings capability (passkeys, Telegram cloud password, proxy, Telegram
media download presets, Telegram sessions, etc.) is available in Rozhinagram.


## Priority change: large integrated chat-surface port

The next port is no longer a sequence of isolated small UI components. The approved target is a single integrated Android View-based chat surface adapted from Telegram's official client, hosted within Rozhinagram navigation and connected through a presentation-model/gateway boundary to the existing Supabase repository.

The implementation scope and acceptance gates are specified in [CHAT_SURFACE_PORT_PLAN.md](CHAT_SURFACE_PORT_PLAN.md). The first vertical slice is the chat shell + message timeline + Telegram-derived message-cell cluster; the second is the composer + reply/edit panels + attachment sheet + emoji/sticker panel; the third is media viewer/playback/transfer presentation.

Important: Telegram's ChatActivity.java is approximately 2.69 MB at the pinned upstream revision and depends directly on Telegram-specific MessageObject/TLRPC, MessagesController, MessagesStorage, SendMessagesHelper, MediaController, AccountInstance and many other controllers. ChatMessageCell, ChatActivityEnterView, ChatAttachAlert and EmojiView are also large and coupled. A one-file copy is not a functioning chat port. The migration must port a coherent presentation subsystem and replace its backend/controller boundary with Rozhinagram interfaces; it must not import Telegram accounts, MTProto, TLObjects, Telegram storage/network or Firebase delivery.

This plan is a scope decision, not a claim that the large chat surface has already been ported. Existing Compose chat remains the active renderer until the replacement passes the documented regression gates.


## Phase 2: authentication, onboarding and profile presentation

The phase now reuses a cohesive set of Compose presentation components adapted from Telegram Android's pinned LoginActivity/ProfileActivity/EditTextBoldCursor patterns:

| Telegram Android source | Rozhinagram adaptation | Integration/status |
|---|---|---|
| `LoginActivity.java` | `TelegramAuthHeader`, `TelegramAuthSectionTitle`, `TelegramAuthPrimaryButton` | Integrated into login and registration |
| `Components/EditTextBoldCursor.java` | `TelegramAuthTextField` | Integrated into username, phone, password, display name, and profile fields |
| `ProfileActivity.java` | `TelegramProfileIdentityHeader` | Integrated into the profile editor; existing avatar/gallery repository actions retained |

The login/register product flow is intentionally not Telegram's phone/SMS flow. It remains Rozhinagram username + display name + phone + password registration, with phone-based sign-in and legacy username sign-in. No OTP, Telegram account/session, MTProto, TLRPC, or Firebase path is introduced.

Shared validation is implemented in `TelegramAuthInputRules.kt` and covered by `TelegramAuthInputRulesTest.kt`. Persian and Arabic-Indic digits normalize to ASCII before repository requests. Profile persistence remains in the existing Supabase ChatRepository. Username/phone mutation is not exposed until a dedicated uniqueness-safe server operation is reviewed.

Phase 2 remains in progress until CI and device-level auth/profile regression checks pass.


## Phase 3: contacts, people directory and search (initial vertical slice)

| Telegram Android source | Rozhinagram adaptation | Status |
|---|---|---|
| `ContactsActivity.java` | Shared search-mode behavior in `MessengerContacts` and `MessengerNewChat` | Debounced search; switch between idle/progress/results/empty states |
| `Adapters/ContactsAdapter.java` | `TelegramPeopleSearchRules` + existing `ChatRepository.searchUsers` | Query normalization and minimum-length gate; Supabase remains the data source |
| `Cells/UserCell.java` | `TelegramPersonRow` | Shared avatar/name/username/action row used by contacts, new-chat/group selection and phone-contact sync |

The first slice preserves profile-photo visibility rules and routes row selection to existing direct-chat/group creation callbacks. It does not yet implement Telegram phonebook import, local address-book persistence, alphabetical sticky sections, or contact deletion. Phonebook sync remains opt-in and uses the existing privacy-aware Edge Function.


### Phase 3 — directory and contact management follow-up

| Telegram Android source | Rozhinagram adaptation | Status |
|---|---|---|
| `ContactsActivity` sectioned contact list | `MessengerContacts` + `TelegramPeopleSectionHeader` | Direct-chat contacts are batch-loaded, sorted and rendered in sticky alphabetic sections |
| `ContactsAdapter` / `UserCell` actions | `TelegramPersonRow` trailing action | Open direct chat; remove current-account direct conversation after confirmation |
| Profile directory access | `ChatRepository.getProfilesByIds` | Only existing direct-conversation peers are requested; existing Supabase RLS remains authoritative |
| Search lifecycle | `MessengerContacts` + `TelegramPeopleSearchRules` | Debounce, cancellation-safe requests, loading/error/empty/results states |

Contact removal calls the existing `delete_direct_chat_for_me` RPC. It does not delete the peer's copy or create a separate cloud address book. Phonebook matching remains opt-in through the existing Edge Function; phone numbers are not persisted as a server-side contacts table.



## Phase 4 — integrated chat surface

| Telegram Android source | Rozhinagram adaptation | Status |
|---|---|---|
| `ChatActivity.java` timeline lifecycle and scroll behavior | `TelegramChatRecyclerHost.kt` | Integrated as the primary message-list host in MessengerChatScreen; native RecyclerView + ListAdapter |
| `ChatMessageCell.java` message-cell composition | Existing `MessengerMessageBubble` hosted in ComposeView rows | Keeps image/video/voice/file/poll/reaction/selection/delete-animation UI while RecyclerView owns virtualization and scroll anchoring |
| Telegram message models | `TelegramChatPortContract.kt` + `TelegramChatPortMapper.kt` | Explicit Telegram presentation models; no TLRPC or MessageObject |
| Telegram data/controller operations | `RozhinagramTelegramChatGateway.kt` | Supabase-backed Flow mapping, send with idempotency/TTL/silent/topic, edit, delete, reaction, read and typing |
| History and latest-message navigation | `TelegramChatRecyclerHost` + existing ChatRepository paging | Older-page loading with scroll offset restoration, latest scroll, keyboard scroll and search-result jump |
| Composer and reply/edit/action panels | Existing Rozhinagram Compose composer and message action layer | Preserved without disabling existing features; media controls move to Phase 5 |

Phase 4 implementation and automated CI gate are complete. CI run 52745126619 passed both build-and-test and backend-auth-validation. APK: 29,420,018 bytes. Real-device/two-account regression remains pending and is not represented as passed.

## Phase 5 — media, files, video and voice (initial implementation slice)

| Telegram Android source | Rozhinagram adaptation | Status |
|---|---|---|
| `ChatAttachAlert.java` / `ChatAttachAlertPhotoLayout.java` | `TelegramMediaPortContract.kt` + `RozhinagramTelegramMediaGateway.kt` | First gateway boundary created; attachment sheet port remains next |
| `PhotoViewer.java` | Existing `MessengerMediaViewer.kt` | Current viewer remains active; Telegram zoom/swipe/full-screen interaction patterns are the reference for the next viewer pass |
| `MediaController.java` voice coordination | `MessengerAudioPlayback.kt` behind `RozhinagramTelegramMediaGateway` | Shared Media3 player exposed through media gateway |
| `ChatMessageCell.java` attachment/voice states | `TelegramMediaPortMapper.kt` + `TelegramPortMediaTransfer` | MIME, transfer state and waveform mapped to media presentation models |
| Telegram media transfer state | Existing `AttachmentTransferStore` + `AttachmentUploadWorker` | ChatScreen enqueue and transfer manager controls now route through media gateway to WorkManager/Supabase Storage |

The initial Phase 5 CI gate (run 52746351426) and the follow-up gateway integration gate (run 52746984832) both passed `build-and-test` and `backend-auth-validation`. Latest debug APK: 29,426,707 bytes; SHA-256 `e77abf5ce39d81f9d0ff613e739243cd1baa1348952090f44cec18990000ee12`. The follow-up also routes ChatScreen attachment/voice enqueue, optimistic transfer bubbles, and transfer-manager controls through the media gateway. No Telegram FileLoader, CDN, media encryption keys or MTProto transport are included. The media viewer, attachment picker, download/cache and device-level transfer tests remain in progress.


## Phase 5 — media/files/voice/video (implementation + CI complete)

| Telegram Android source | Rozhinagram adaptation | Status |
|---|---|---|
| ChatAttachAlert.java / ChatAttachAlertPhotoLayout.java | TelegramAttachmentSheet.kt + Android Photo Picker/SAF callbacks | Attachment sheet with single/multi media and file selection; poll/sticker/TTL/schedule/silent actions preserved |
| PhotoViewer.java | MessengerMediaViewer.kt | Zoom/pan, swipe between chat media, caption, share and download |
| MediaController.java | MessengerAudioPlayback.kt + MessengerMediaCache.kt | Shared Media3 voice playback, disk cache, audio focus |
| Telegram video viewer lifecycle | MessengerMediaViewer.kt | Media3 video lifecycle, manual-pause preservation and PiP |
| ChatMessageCell.java media states | TelegramMediaPortMapper.kt + TelegramPortMediaTransfer | MIME, transfer state, progress and waveform mapping |
| Telegram transfer controls | RozhinagramTelegramMediaGateway.kt, AttachmentTransfersDialog.kt | WorkManager/Supabase upload queue and DownloadManager download history with retry/cancel |

CI run https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187 passed both jobs. APK artifact https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187/artifacts/18241214640, 29,450,118 bytes; artifact SHA-256 2f6207ffa1d78a6541f48f9b1b6d3c877176f389457ad69afe5ffd88d586d5f1. Device-level acceptance remains pending.

## Phase 6 — groups and channels (implementation + CI complete; device validation pending)

| Telegram Android source / behavior | Rozhinagram adaptation | Status |
|---|---|---|
| `ChatUsersActivity.java` / `Cells/ManageChatUserCell.java` | `TelegramConversationComponents.kt`, `ConversationMembersDialog` | Shared member row, avatar/name/subtitle and role presentation; GPL attribution recorded |
| Telegram member action hierarchy | `TelegramConversationRules.kt`, `ConversationMembersDialog` | Owner/admin/member affordances, self/owner protection and admin hierarchy; unit tested |
| Telegram admin management affordances | `AdminPermissionsDialog.kt` + `ChatRepository.setConversationAdminRole` | Granular group-admin permissions for members/topics/invites/info/messages/delete |
| Telegram invite/join request flows | `InviteJoinDialog.kt`, `JoinRequestsDialog.kt`, ChatRepository RPC methods | Invite, expiry/use limits, join request approval/rejection |
| Telegram public channel preview before joining | `PublicConversationPreviewDialog`, `MessengerSearchDialog` | Preview is explicit; opening search result does not auto-join |
| Public/private discovery | `searchPublicGroups`, `searchPublicChannels`, group visibility controls | Only public groups/channels are discoverable; private groups require invite |
| Channel publishing restrictions | ChatScreen composer gate + Supabase RLS insert policy | Subscribers cannot publish; current backend supports owner-only channel publishing and no separate channel-admin role |
| Testable UI policy rules | `TelegramConversationRulesTest.kt` | Role labels, posting, discovery, member actions, invite and join-request permissions covered |

CI run: https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524 — `build-and-test` and `backend-auth-validation` both passed. APK artifact: https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524/artifacts/18243675391 (29,449,983 bytes; SHA-256 `5925f8e29b493bb0db61076c38040d8895eb5ab5a52ad2037a2ad2617574796e`).

Physical-device and two-account regression testing remains a pre-release gate.


## Phase 7 — settings, appearance and privacy (started)

| Telegram Android source / behavior | Rozhinagram adaptation | Status |
|---|---|---|
| `ThemeActivity.java` theme selection, accent palette and preview | `MessengerAppearancePage.kt` | First Compose page wired into MessengerSettings; local SharedPreferences only |
| Telegram settings cell and section hierarchy | `TelegramSettingsComponents.kt` | Existing Compose adaptations reused for the new page |
| Palette bounds / safe selection | `TelegramAppearanceRules.kt`, `TelegramAppearanceRulesTest.kt` | Unit tests cover negative, oversized and empty-palette indices |
| `SettingsActivity.java` settings grouping and search patterns | `MessengerSettings` in `HomeScreen.kt` | Existing settings retained; phase 7 review ongoing |
| `PrivacySettingsActivity.java` privacy option grouping | `MessengerPrivacySettingsDialog` + `ChatRepository.updatePrivacySettings` | Existing Supabase-backed controls preserved; backend-policy audit remains |

Pinned Telegram Android revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`. Initial CI run: https://github.com/amzlearn644-arch/AMZ/actions/runs/52757020391 (both build-and-test and backend-auth-validation passed). Debug artifact: https://github.com/amzlearn644-arch/AMZ/actions/runs/52757020391/artifacts/18243648120.

Phase 7 is in progress. Do not mark complete until privacy/backend policy review, settings regression tests and device validation are complete.


### Phase 7 — privacy rules and appearance restoration

| Area / upstream reference | Rozhinagram implementation | Status |
|---|---|---|
| Telegram `PrivacySettingsActivity.java` section/cell hierarchy; shared `TelegramSettingsComponents.kt` adaptations from `HeaderCell`, `TextSettingsCell`, `TextCheckCell` | `MessengerPrivacySettingsDialog` | Reuses existing Telegram-inspired settings cells; data behavior stays on Supabase |
| Supabase privacy-aware profile view and Storage RLS | `TelegramPrivacyRules.kt`, existing profile/photo repository | Client helper tests mirror visibility semantics; server remains authoritative |
| Supabase Realtime typing policy | `TelegramPrivacyRules.canBroadcastTyping` | Unit-tested: everyone, direct-conversation contacts, nobody |
| Supabase read-receipt policy and `mark_conversation_read` | `TelegramPrivacyRules.shouldCreateReadReceipt` | Unit-tested enabled/disabled behavior |
| Supabase profile search RLS | `TelegramPrivacyRules.canAppearInSearch` | Unit-tested self/shared-conversation exceptions |
| SharedPreferences restoration lifecycle | `AMZMessengerTheme` in `MainActivity.kt` | Prevents first composition from overwriting saved accent/wallpaper/font defaults before restore completes |

CI run: https://github.com/amzlearn644-arch/AMZ/actions/runs/52758619551 — both jobs passed. APK: https://github.com/amzlearn644-arch/AMZ/actions/runs/52758619551/artifacts/18244188606 (29,467,478 bytes; SHA-256 `b00e8493835e18889e2c3d33b59f0e10f9069fe7013c25000993fbeef59ea8a5`).

Device-level validation and active-device/app-lock regression checks remain open.


| Telegram-inspired settings / security area | Rozhinagram implementation | Status |
|---|---|---|
| PIN entry and secure local passcode handling | `AppLockGate.kt`, `AppLockSettingsDialog.kt`, `AppLockStore.kt`, `AppLockPinRules.kt` | Persian/Arabic/ASCII digits normalized; PBKDF2-HMAC-SHA256 salted storage retained; tests cover localized input |


## Product fidelity correction and Phase 8

| Requirement | Required source/approach | Current status |
|---|---|---|
| Full Telegram-like UI, not merely Rozhinagram-styled Compose | Port cohesive Telegram Android Java/View/RecyclerView clusters; adapt only account/backend/navigation boundaries | Explicit acceptance requirement added; current UI is not yet a full Telegram clone |
| Notifications controller behavior | Telegram `NotificationsController.java` and `NotificationsSettingsActivity.java` at pinned revision; retain Pushy delivery + Supabase policy | Source reviewed; Phase 8 audit underway |
| Dedicated notification identity | Rozhinagram monochrome vector icon | Implemented in `ic_notification_rozhinagram.xml` and used by `PushReceiver` |
| Notification action cancellation | Preserve coroutine cancellation in receiver | Implemented and CI-verified |

Phase 7 implementation/CI gate is closed; device acceptance remains a manual test. Phase 8 started; see README for the current gate and remaining validation.


## Telegram dialogs shell — first high-fidelity pass

| Telegram upstream | Rozhinagram change | Status / constraints |
|---|---|---|
| `DialogsActivity.java` + `ActionBar.java` at pinned revision | `HomeScreen.kt` / `MessengerHome`: Telegram-style product title, search + compose actions, drawer-first navigation; removed bottom navigation and FAB | Implemented; Supabase-backed destinations/actions preserved |
| Telegram main drawer/navigation pattern | Existing `TelegramDrawerLayout` and drawer entries; added Calls to drawer | Implemented; no Telegram account/navigation stack |
| `DialogCell.java` + `DialogsAdapter.java` | Existing `TelegramDialogCell.kt` + Compose list | Not yet a direct class port; source dependency audit done; next migration target is a cohesive dialog-cell/adapter cluster with Supabase model adapter |

The original `DialogsActivity.java` (757,869 bytes), `DialogCell.java` (~342 KB), and `DialogsAdapter.java` are strongly coupled to Telegram controllers/TLRPC/Theme/MessageObject/Stories. No claim is made that those complete classes were copied. The first shell change adapts their UI structure only; next step should port a coherent list-cell cluster while keeping the app's backend independent.


## Dialog list fidelity — first implementation slice

- Upstream reviewed at pinned Telegram revision: `DialogsActivity.java`, `DialogCell.java`, `DialogsAdapter.java`.
- `TelegramDialogCell.kt` adjusted toward upstream `DialogCell` geometry: 70dp default row height, 55dp avatar, 72dp text start, Telegram-like title/preview sizing and removal of the non-Telegram conversation-type icon.
- Current implementation is a presentation adaptation over `ConversationItem`; it is not a wholesale import of the upstream View class. The upstream class has deep dependencies on Telegram controllers, TLRPC, image receiver, theme and stories.
- Next: native RecyclerView/ViewHolder dialog-list cluster and a Rozhinagram model adapter; then screenshot/device comparison and interaction tests.


## Final architecture decision — Telegram Android UI + existing Supabase backend

| Concern | Decision |
|---|---|
| Android client UI/behavior | Reuse official Telegram Android source as deeply as technically possible; replace current Rozhinagram UI where needed |
| Backend/server | Keep the existing Supabase project and data |
| Accounts/authentication | Keep Rozhinagram's independent phone/username/password flow; no Telegram account login or SMS |
| Messaging/groups/channels/media | Supabase-backed adapters/repositories; preserve existing data |
| Push | Keep Pushy |
| Telegram MTProto/TLRPC/session | Must not be a runtime dependency |
| Brand | Rozhinagram |
| Licensing | GPL-2.0-or-later obligations, attribution and corresponding source |

Do not replace Supabase with Telegram infrastructure. Direct upstream UI classes may require dependency isolation or adapter layers; document every case where a cohesive source cluster cannot be reused directly.

## Direct upstream source integration — 2027-01-01

| Telegram upstream source (pinned revision) | Runtime destination | Supabase boundary | Status |
|---|---|---|---|
| `Components/ButtonBounce.java` | `android-messenger/app/src/main/java/org/telegram/ui/Components/ButtonBounce.java` | View-only press/release animation; no backend dependency | Imported and wired into main ActionBar buttons |
| `Components/CubicBezierInterpolator.java` | `android-messenger/app/src/main/java/org/telegram/ui/Components/CubicBezierInterpolator.java` | Pure animation timing; no backend dependency | Imported as upstream support class |
| `ActionBar` button host | `TelegramBounceIconButton.kt` | Compose host wraps a native Android View; click callbacks remain existing app actions | Integrated for menu/search/compose |

The two Java classes are direct upstream source imports, not Compose reimplementations. CI run `53190678812` passed both Android build/unit tests and backend validation; artifact size 29,472,204 bytes, SHA-256 `1cffe596a84e10fe5a21b85d6275ef31c0a8045a451864c7d58cb88a41ab7665`. Device visual/interaction validation remains open. Next target: a cohesive native dialog-list/RecyclerView cluster with a mapper from Supabase `ConversationItem` and no TLRPC/session dependency.
## Native dialogs list integration — 2027-01-01

| Upstream reference | Rozhinagram runtime integration | Data boundary | Status |
|---|---|---|---|
| `DialogsActivity.java` / `DialogsAdapter.java` | `TelegramDialogsRecycler.kt` native RecyclerView + ListAdapter + DiffUtil | `TelegramDialogsEntry.Conversation(ConversationItem)` | Main Chats tab switched from LazyColumn; Telegram controller/TLRPC stack excluded |
| `RecyclerItemsEnterAnimator.java` | `TelegramRecyclerItemsEnterAnimator.kt` | AndroidX RecyclerView child views | Focused source adaptation; uses imported Telegram CubicBezierInterpolator |
| `DialogCell.java` | `TelegramDialogCell.kt` | Existing Supabase ConversationItem and message state | Current row renderer retained; native View cell migration is next |

Tests: `TelegramDialogsDiffRulesTest.kt` covers conversation identity, content updates and header identity. Build/device verification is pending.
## Native DialogCell rendering — 2027-01-01

| Telegram upstream reference | Rozhinagram runtime | Notes |
|---|---|---|
| `Cells/DialogCell.java` visual hierarchy and common row metrics | `TelegramDialogCellView.kt` | Native Android View row; adapted for `ConversationItem`, Coil avatar loading, delivery state and Supabase callbacks. Not a direct source copy because upstream class depends on TLRPC/Theme/MessagesController and Telegram session state. |
| `DialogsAdapter` recycling pattern | `TelegramDialogsRecycler.kt` | Native RecyclerView/ListAdapter with separate native conversation-cell and Compose header view types. |
| Telegram dialog sent/read indicator behavior | `TelegramDialogCellView.kt` + `MessageStatusStore` | Native indicator updates from shared status listener; existing Supabase delivery state retained. |

## Expanded native Telegram UI integration — 2027-01-02

| Telegram Android upstream | Rozhinagram runtime | Status / boundary |
|---|---|---|
| `org.telegram.ui.Cells.TextDetailSettingsCell` | `TelegramNativeSettingsScreen.kt` | Direct upstream cell used in settings list; actions route to existing Supabase-backed pages. |
| `org.telegram.ui.Components.ButtonBounce` | `TelegramChatToolbarView.kt`, `TelegramBounceIconButton.kt` | Direct upstream press animation used by toolbar buttons. |
| `org.telegram.ui.Components.EditTextBoldCursor` | Evaluated for `TelegramNativeMessageInput.kt` | Not imported: it extends `EditTextEffects` and requires a Telegram blur/theme/editor dependency chain not present in the app module. Current composer remains a Telegram-styled Android `EditText`. |
| Telegram profile/settings presentation patterns | `TelegramNativeAccountScreens.kt` | Native profile editor, peer profile, gallery and privacy controls; not a wholesale Activity import. |
| Telegram EmojiView tab concept | `TelegramNativeEmojiPanel.kt` | Presentation adaptation only. Current sticker collection is Unicode/emoji; GIF is imported from device. Telegram's server-backed packs and inline GIF search are not connected. |
| Telegram ChatActivity list lifecycle patterns | `TelegramChatRecyclerHost.kt` | RecyclerView + DiffUtil + Supabase presentation models; full upstream ChatMessageCell is not yet integrated. |

### Explicit blockers to a literal whole-client import
- `EmojiView` requires Telegram `BaseFragment`, `TLRPC`, `MediaDataController`, `NotificationCenter`, Telegram sticker/GIF services and account state.
- `ChatMessageCell` requires Telegram `MessageObject`, `TLRPC`, `MessagesController`, `Theme`, `ImageReceiver` and Telegram media services.
- Directly importing these classes would reintroduce Telegram account/network dependencies and would not make them render Supabase message models. Keep the Supabase adapter boundary until equivalent model/view bridges exist.

 
## Telegram message bubble geometry — 2027-01-02

| Telegram Android upstream | Rozhinagram runtime | Status / boundary |
|---|---|---|
| `MessageDrawable.generatePath(...)` in `org.telegram.ui.ActionBar.MessageDrawable` | `TelegramMessageBubbleShape.kt` | Compose path now follows the upstream text-bubble geometry: asymmetric incoming/outgoing paths, grouped corner radii, and tail arc. Media bubbles use full rounded corners. |
| Full `MessageDrawable.draw(...)` | Not imported as a whole | Theme shaders, blur/wallpaper integration, NinePatch cache, animated gradient and native theme provider remain outside this port. |

The upstream `ChatMessageCell` is still not imported; it depends on Telegram's
message/account/media model stack. The current Supabase-backed RecyclerView timeline
continues to render existing Rozhinagram message models.
