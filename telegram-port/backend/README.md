# Rozhinagram Auth API (isolated)

Independent authentication service for the TGPORT-7K29 experimental client. It is not connected to the production Rozhinagram database or credentials.

## Implemented endpoints

- `POST /v1/auth/register`: phone + username + password; no SMS.
- `POST /v1/auth/login`: phone OR username + password.
- `POST /v1/auth/refresh`: rotates one-time refresh tokens.
- `POST /v1/auth/logout`: revokes the supplied refresh token.
- `GET /v1/auth/me`: reads the authenticated profile.
- `GET /v1/contacts?q=<username>`: searches usernames (minimum 3 characters).
- `GET /v1/chats`: lists the signed-in user's direct conversations.
- `POST /v1/chats/direct`: opens or creates a one-to-one conversation using `{ "userId": "..." }`.
- `GET /v1/chats/:chatId/messages`: loads recent messages.
- `POST /v1/chats/:chatId/messages`: sends a text message using `{ "text": "...", "replyToMessageId": "<optional-message-uuid>" }`; replies are validated to belong to the same conversation.
- `POST /v1/chats/:chatId/read`: updates the read marker.
- `GET /v1/push/status`: tells the authenticated client whether server-side Pushy delivery is configured.
- `POST /v1/push/devices`: securely associates the signed-in account with its Pushy device token.
- `DELETE /v1/push/devices`: unregisters the current device token from the account.
- `POST /v1/push/presence`: updates the device's currently open chat so the server can avoid sending a push for that chat.
- `GET /health`: health check.

Phone is currently constrained to the Iranian 11-digit mobile format `09xxxxxxxxx`. Usernames are case-insensitive and limited to 3–32 ASCII letters, digits, and underscores. Passwords are 8–128 characters and hashed using Argon2id. Access tokens expire after 15 minutes by default; refresh tokens are random, stored only as SHA-256 hashes, rotated on refresh, and expire after 30 days by default. Registration/login endpoints are rate limited.

## Local development

1. Install Node.js 22+ and PostgreSQL 15+.
2. Copy `.env.example` to `.env` and set a private database URL and a random JWT secret of at least 32 bytes.
3. Install packages: `npm install`.
4. Apply schema: `npm run migrate` (auth, direct messaging, message replies, and Pushy device/presence tables).
5. Start: `npm start`.
6. Tests: `npm test`.

Set `PUSHY_SECRET_API_KEY` in the backend environment to enable server-side Pushy delivery. Configure the Android app with the non-secret `ROZHINAGRAM_PUSHY_APP_ID` Gradle property when the Pushy dashboard app ID differs from the experimental Android package name. Never commit `.env`, database URLs, JWT secrets, Pushy secret API keys, or production credentials. Do not point this service at the production Supabase project. This service requires its own isolated PostgreSQL database.

## API examples

Register:
```json
{ "phone": "09123456789", "username": "amin_user", "password": "use-a-long-unique-password" }
```

Login:
```json
{ "identifier": "amin_user", "password": "use-a-long-unique-password" }
```
The `identifier` may instead be the registered phone number.

## Current limitations

- No SMS or phone ownership verification. The phone number is an identifier only.
- No password recovery yet. Recovery must be designed separately; without SMS or verified email, a one-time recovery code is the safest practical option.
- No public deployment or database has been provisioned. No hosting costs have been incurred.
- Direct text chat, contact search and read markers are implemented in the isolated API and experimental Android adapter. The client refreshes chat lists by polling every 5 seconds; this is not realtime delivery.
- Media uploads, groups, channels, typing/presence, message edits/deletes and delivery receipts are not implemented yet. Pushy Android device registration, active-chat suppression, and backend message push delivery are implemented behind the optional `PUSHY_SECRET_API_KEY` setting. Reply-to-message references are supported for text messages.
- Access-token refresh is available on the API but automatic client refresh/retry still needs to be added.
- Production hardening still needed before real users: TLS-only deployment, secret rotation, operational monitoring, backups, abuse monitoring, and review of privacy/data-retention requirements.
