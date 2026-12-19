# Rozhinagram

Android messenger built with Kotlin, Jetpack Compose and Supabase.

## Included in this branch

- Direct chats, groups and channels, reactions, replies, edits, polls, expiring messages and stories.
- Durable text outbox with duplicate-safe retries and WorkManager delivery.
- Background attachment uploads with retry/history, DownloadManager downloads with in-app history/progress, and image resizing/compression.
- Animated GIF attachments and built-in emoji sticker packs.
- Encrypted offline cache for the latest 250 messages per conversation (AES-GCM, Android Keystore).
- Scheduled messages, send-when-recipient-is-online in direct chats, and silent messages.
- Group forum topics with per-topic message threads, invite approval requests, granular administrator permissions and moderation audit entries.
- Channel analytics, story audience controls, close-friends lists and story replies.
- Custom conversation folders.
- PIN/biometric app lock, phone-number sign-in and mandatory phone onboarding, active-device registry and revocation checks.
- Opt-in phone-contact discovery for accounts with verified phone numbers.
- FCM notification service and server-side notification dispatcher.

## External setup required

### Firebase Cloud Messaging
1. Create an Android Firebase app for the same application ID as this project.
2. Add Firebase values to local android-messenger/gradle.properties (do not commit secrets):
   - FIREBASE_API_KEY
   - FIREBASE_APP_ID
   - FIREBASE_PROJECT_ID
   - FIREBASE_SENDER_ID
3. In Supabase Dashboard → Edge Functions → Secrets, set:
   - FCM_PROJECT_ID
   - FCM_CLIENT_EMAIL
   - FCM_PRIVATE_KEY (service-account private key; preserve newlines as \\n)
4. Install/rebuild the app and allow Android notifications.

The edge function is deployed, but real push delivery remains disabled until the Firebase app and service-account values are supplied.

### Contact discovery
Contact sync is opt-in and requests Android READ_CONTACTS. Numbers are sent over HTTPS for one-time matching against verified Supabase Auth phone numbers; the function does not persist the submitted address-book numbers. Users without a verified phone number cannot be discovered by phone.

## Security limitations that must not be misrepresented

- This branch does not claim audited end-to-end encryption. The existing message transport is protected by HTTPS and Supabase access controls, but the service can still access message contents. A vetted Signal-protocol integration, multi-device key lifecycle, recovery, identity verification and independent security audit are still required before enabling E2EE.
- Device revocation is enforced by Rozhinagram's device registry and client re-checks. It is not a per-device revocation of the underlying Supabase Auth refresh token.
- App lock protects the app UI; it does not encrypt the entire application database or the outbox.
- Media processing currently resizes/compresses images; it is not a full crop/markup/video-editing suite.
- Built-in stickers are emoji-based. GIFs can be attached and played, but a searchable third-party sticker/GIF catalog is not bundled.
- Voice/video/group calls are intentionally excluded per product scope.

## Build

The GitHub Actions workflow 'Build Rozhinagram APK' runs on changes under android-messenger/ and produces the Rozhinagram.apk artifact.
