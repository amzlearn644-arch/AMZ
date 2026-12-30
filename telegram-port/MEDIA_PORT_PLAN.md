# Telegram-derived media port plan

This plan tracks Phase 5 of the Rozhinagram Telegram Android integration. The target is Telegram-like media presentation and interaction while retaining Rozhinagram identity, Supabase Storage, WorkManager, Media3, and existing privacy/access rules.

## Upstream reference

Pinned Telegram Android revision: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`.

Reviewed source clusters:
- `TMessagesProj/src/main/java/org/telegram/ui/PhotoViewer.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlert.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Components/ChatAttachAlertPhotoLayout.java`
- `TMessagesProj/src/main/java/org/telegram/messenger/MediaController.java`
- `TMessagesProj/src/main/java/org/telegram/ui/Cells/ChatMessageCell.java`

These Telegram classes have extensive dependencies on Telegram's FileLoader, protocol objects, account state, image pipeline and media session. The port adapts coherent UI/interaction patterns through small interfaces rather than importing those controllers or transport layers.

## Rozhinagram services to preserve

- Upload queue: `AttachmentTransferStore` + WorkManager `AttachmentUploadWorker`.
- Storage: existing `ChatRepository.uploadAttachment` and Supabase Storage authorization.
- Playback: `MessengerAudioPlayback` shared Media3 player and `VoiceRecorder` microphone recorder/waveform.
- Viewer: `MessengerMediaViewer.kt` existing zoom/pan image and Media3 video implementation.
- Transfer UI: `AttachmentTransfersDialog.kt` with progress, pause/resume/cancel/retry.
- Existing privacy, TTL, topic, caption, profile visibility, and notification behavior must remain unchanged.

## Implementation order

1. **Media boundary and transfer state** — completed first slice:
   - `TelegramMediaPortContract.kt`
   - `TelegramMediaPortMapper.kt`
   - `RozhinagramTelegramMediaGateway.kt`
   - Route ChatScreen attachment/voice enqueue and transfer status through the gateway.
   - Route transfer manager pause/resume/cancel/retry through the gateway.
2. Port Telegram-like attachment sheet interaction to Android Photo Picker/SAF without broad storage permission.
3. Upgrade media viewer interactions: pinch zoom, pan, swipe between media, download/share and caption, using authorized Supabase URLs.
4. Complete video playback lifecycle, audio focus, fullscreen controls and Picture-in-Picture.
5. Integrate voice waveform/seek/play/pause with the shared Media3 player and robust lifecycle.
6. Complete downloads, offline cache, retry and large-file progress/cancel.
7. Verify media privacy, RLS/Storage access, two-account behavior and device-level performance.

## Phase 5 first slice — 2026-12-30

Implemented:
- A media-specific presentation contract and typed transfer model.
- MIME classification for photo/video/GIF/voice/audio/document.
- Mapping for queued/uploading/retrying/paused/completed/failed/cancelled transfer states.
- Waveform normalization to at most 64 samples, each in 0..31.
- `RozhinagramTelegramMediaGateway` delegates to existing WorkManager/Supabase Storage upload pipeline and shared Media3 voice playback.
- ChatScreen now enqueues image/video/file and recorded voice via the media gateway and consumes mapped transfer records for optimistic media bubbles.
- Attachment transfer manager now uses the media gateway for transfer listing and pause/resume/cancel/retry.
- Unit tests cover MIME, state, waveform and transfer metadata.

Initial CI run 52746351426 passed both `build-and-test` and `backend-auth-validation`. A follow-up after connecting the gateway to ChatScreen optimistic transfer bubbles and transfer-manager controls also passed both jobs: [run 52746984832](https://github.com/amzlearn644-arch/AMZ/actions/runs/52746984832). Latest APK artifact size 29,426,707 bytes; SHA-256 `e77abf5ce39d81f9d0ff613e739243cd1baa1348952090f44cec18990000ee12`. This verifies compilation and automated tests only; device-level media checks remain outstanding.

## Remaining regression gates

- Photo Picker and SAF permissions, including persisted URI permissions.
- Image/GIF/video viewer navigation, zoom and cache.
- Large uploads, cancellation, retry, process death and offline recovery.
- Voice recording/playback, waveform and audio focus.
- Storage authorization and cross-account access denial.
- RTL, accessibility, lifecycle/rotation and two-device tests.
- Pushy notifications remain unchanged and suppressed for the active chat.
- No Telegram FileLoader, CDN, media encryption keys, account/session, MTProto or Firebase in the delivery path.

## Licensing

Telegram-derived presentation/interaction adaptations remain under GPL-2.0-or-later. Keep upstream notices and the corresponding source/license with distributed source and binaries. See `THIRD_PARTY_NOTICES.md`.


## Phase 5 implementation completion — 2026-12-30

Implementation and automated CI gate are complete; physical-device acceptance remains outstanding.

Completed:
- TelegramAttachmentSheet.kt adapts Telegram ChatAttachAlert / ChatAttachAlertPhotoLayout interaction patterns and exposes file, audio, photo, video, multi-file and multi-media actions plus existing poll/sticker/TTL/schedule/silent actions.
- Android Photo Picker and SAF are used without broad storage permissions; selected content URIs receive persisted read grants where supported.
- MessengerMediaViewer.kt supports zoom/pan, swipe navigation across chat media, caption, share and download.
- Media3 video playback uses the shared disk cache, lifecycle-aware pause/resume, preserves manual pause, requests managed audio focus and supports PiP.
- MessengerAudioPlayback uses the scoped Media3 cache for shared voice playback; VoiceRecorder continues to provide 64-sample waveform data and existing recording behavior.
- Upload transfers remain on WorkManager + Supabase Storage with progress/pause/resume/cancel/retry. Download history uses DownloadManager with progress/cancel and retry while the signed URL remains valid.
- No Telegram FileLoader, CDN, media key/session, account state, MTProto or Firebase path was added.

Final CI: https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187, commit a023dcc27ac9b23cc81361009787f0188ba702de. Both build-and-test and backend-auth-validation passed. Debug artifact: https://github.com/amzlearn644-arch/AMZ/actions/runs/52753895187/artifacts/18241214640, 29,450,118 bytes, SHA-256 2f6207ffa1d78a6541f48f9b1b6d3c877176f389457ad69afe5ffd88d586d5f1.

Remaining manual gates: large-file transfer on device, process-death/offline recovery, Photo Picker/SAF behavior across Android versions, playback/recording on real hardware, RTL/accessibility/rotation, storage cross-account denial and two-device tests. Pushy behavior must remain unchanged.
