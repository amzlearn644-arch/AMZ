# Rozhinagram Large Telegram Chat-Surface Port

Status: approved implementation direction for TGPORT-7K29. This document defines a large, cohesive chat-screen port; it is not a claim that the port is already implemented.

## Goal

Replace the current Compose-built chat presentation incrementally with a substantial Android View-based presentation layer adapted from the pinned official Telegram Android client. The result should behave as one integrated chat surface, rather than a collection of isolated Telegram-like widgets.

The port must keep Rozhinagram as an independent Supabase messenger:
- Supabase remains the only source of users, conversations, messages, receipts, membership, media metadata and authorization.
- Pushy remains the notification provider.
- Rozhinagram login, profile, privacy, Persian localization and application identity remain authoritative.
- No Telegram API credentials, account/session storage, TLObjects, MTProto transport, Telegram cloud services or Firebase notification delivery are introduced.

## Why ChatActivity cannot simply be copied as one file

At the pinned upstream revision, ChatActivity.java is approximately 2.69 MB and ChatMessageCell.java, ChatActivityEnterView.java, ChatAttachAlert.java and EmojiView.java are each very large. ChatActivity directly references Telegram's MessageObject/TLRPC models, MessagesController, MessagesStorage, SendMessagesHelper, MediaController, NotificationCenter, AccountInstance, Theme, file/image loaders, bot, wallet, story, VoIP and other Telegram-specific services.

Copying ChatActivity.java alone would not create a working chat screen; it would create a large uncompilable dependency graph and risk importing Telegram account/network behavior. Therefore the large port is a coherent presentation subsystem plus an explicit Rozhinagram adapter boundary—not an unmodified ChatActivity drop-in.

## Large vertical slice to port

### A. Chat surface shell
- Chat header and action menu
- RecyclerView-based message timeline and scroll/prefetch behavior
- Date separators, unread boundary, loading/empty states
- Selection/action mode and contextual message menu
- Reply/edit/forward presentation panels
- Keyboard/insets and bottom composer coordination

### B. Message presentation cluster
- Telegram ChatMessageCell rendering and its required message subcells
- Text entities, links, selection, reactions and delivery/read state visuals
- Photo/video/document/audio/voice/contact/location/poll message layouts
- Grouped media layout and sender/avatar grouping
- Message transition/animation helpers and accessibility behavior

### C. Composer cluster
- ChatActivityEnterView interaction model
- Reply/edit preview and typing state
- Attachment sheet and photo/document/contact/location/poll entry points
- Emoji/sticker/GIF panel and tab navigation
- Voice recording hold/lock/cancel/preview states
- Send button, text formatting and draft handling

### D. Media cluster
- Telegram media viewer and thumbnail-to-fullscreen transitions where separable
- Image/video/audio playback UI controls
- Download/progress/retry/cancel presentation
- Media cache and transfer operations must be implemented by Rozhinagram's repository/storage layer, not Telegram FileLoader or MTProto.

## Integration architecture

The host will be a native Android View surface embedded in the existing app navigation (Compose AndroidView interop is acceptable during migration). Telegram-derived UI classes will be grouped in a clearly marked package with upstream path and commit attribution.

A narrow bridge will map existing domain data into presentation-only models:
- Conversation identity and title
- Current Rozhinagram user and peer/member presentation
- Message ID, sender, timestamp, text/entities, reply reference and delivery state
- Attachment metadata and authorized Supabase Storage URLs
- Group/channel capabilities and permissions
- Existing privacy-filtered presence state

All actions flow back through a Rozhinagram gateway backed by the current ChatRepository and existing upload/download services. Telegram view code must not call Supabase directly and must not receive raw Supabase credentials.

## Dependency strategy

1. Pin and retain the upstream commit already recorded in the submodule.
2. Trace the full import and call graph of the chat UI classes before copying them.
3. Separate reusable UI/rendering helpers from Telegram controllers and protocol models.
4. Replace Telegram services with narrow interfaces for theme, image loading, media transfer, message actions, localization, permissions, haptics and navigation.
5. Keep GPL-2.0-or-later notices, upstream copyright headers and complete corresponding source availability for derivative files.
6. Do not remove notices or disguise derivative code as original Compose code.

## Implementation order

1. Build a dependency inventory for ChatActivity, ChatMessageCell, ChatActivityEnterView, ChatAttachAlert, EmojiView, ChatReplyContainer, ChatActivityEnterTopView and required chat cells.
2. Create presentation models and gateway interfaces matching existing Rozhinagram repository capabilities.
3. Port the chat shell + timeline + message-cell cluster as one working screen.
4. Port composer + reply/edit panels + attachment sheet + emoji/sticker panel as one working composer.
5. Port media viewer/playback/transfer UI and bind it to existing Supabase Storage and Media3 services.
6. Remove the old Compose chat surface only after feature parity and regression tests pass.
7. Build and test on two real accounts/devices before producing a candidate APK.

## Required regression gates

- Persian RTL alignment, Persian digits and emoji insertion at the end of the text
- No overlapping emoji rows; keyboard and emoji panel never open together incorrectly
- First incoming message appears without restarting the app
- Latest-message scroll, history pagination and smooth scrolling
- Reply/edit/forward, multi-select, delete-for-both and selection animations
- Image, video, file and voice upload/download/retry and cache behavior
- Voice recording/playback and audio focus/lifecycle
- Group sender labels/avatars and channel admin-only posting
- Existing Supabase authorization and profile-photo privacy
- Pushy behavior remains unchanged, including suppression while the relevant chat is open
- No Telegram account/network requests and no Firebase dependency in the product delivery path

## Acceptance criteria

The implementation gate is complete when MessengerChatScreen uses TelegramChatRecyclerHost as its primary message timeline, core text actions (send/edit/delete/reaction/read/typing) pass through RozhinagramTelegramChatGateway, the old LazyColumn timeline is removed, existing rich Compose message cells/composer remain functional, and CI passes. Extended operations such as pin/forward/polls continue to use the existing ChatRepository callbacks until their gateway contracts are added. Real-device/two-account regression is a separate final acceptance gate; a build-only success is not represented as device verification.



## Implementation progress — Phase 4 integrated timeline (2026-12-30)

Status: **implementation + automated CI gate complete; real-device/two-account regression pending.**

Implemented:
- `TelegramChatRecyclerHost.kt` is the primary message-list renderer in `MessengerChatScreen`, using RecyclerView/ListAdapter with stable message identity and scroll anchoring.
- Each RecyclerView row hosts the existing `MessengerMessageBubble` through ComposeView with the parent composition context, preserving rich image/video/voice/file/poll/reaction/selection/delete animation UI.
- Supabase/cache/Realtime-backed ChatScreen message state is bridged through StateFlow to `RozhinagramTelegramChatGateway` and mapped to Telegram presentation models.
- Core actions now route through the gateway: text send with original idempotency ID/TTL/silent/topic metadata, edit, delete-for-me/delete-for-everyone, reaction, read receipt and typing state.
- Older-page pagination restores the previous visible message and pixel offset; latest scroll, search-result jump and keyboard scroll use the RecyclerView host.
- Existing Compose composer, emoji picker, voice recording and media viewer remain active. No partial replacement disabled them.
- CI run 52745126619 passed `build-and-test` and `backend-auth-validation`; debug artifact size 29,420,018 bytes.

Outstanding final acceptance:
- Manual test on two real accounts/devices for Persian RTL, IME, rotation, scroll/history, reply/edit/delete/reaction, presence/receipts and Pushy notification suppression.
- Extended actions such as pin, forward, poll voting and saved-message callbacks still call the existing ChatRepository from the host Compose action layer; they are not misrepresented as gateway-routed.
- The standalone `TelegramChatSurfaceView` is a reusable shell prototype; the integrated RecyclerView host is the production timeline in this phase.

Phase 5 media work is tracked separately in `MEDIA_PORT_PLAN.md`.
