# Rozhinagram Auth API (isolated)

Independent authentication service for the TGPORT-7K29 experimental client. It is not connected to the production Rozhinagram database or credentials.

## Implemented endpoints

- `POST /v1/auth/register`: phone + username + password; no SMS.
- `POST /v1/auth/login`: phone OR username + password.
- `POST /v1/auth/refresh`: rotates one-time refresh tokens.
- `POST /v1/auth/logout`: revokes the supplied refresh token.
- `GET /v1/auth/me`: reads the authenticated profile.
- `GET /health`: health check.

Phone is currently constrained to the Iranian 11-digit mobile format `09xxxxxxxxx`. Usernames are case-insensitive and limited to 3–32 ASCII letters, digits, and underscores. Passwords are 8–128 characters and hashed using Argon2id. Access tokens expire after 15 minutes by default; refresh tokens are random, stored only as SHA-256 hashes, rotated on refresh, and expire after 30 days by default. Registration/login endpoints are rate limited.

## Local development

1. Install Node.js 22+ and PostgreSQL 15+.
2. Copy `.env.example` to `.env` and set a private database URL and a random JWT secret of at least 32 bytes.
3. Install packages: `npm install`.
4. Apply schema: `npm run migrate`.
5. Start: `npm start`.
6. Tests: `npm test`.

Never commit `.env`, database URLs, JWT secrets, or production credentials. Do not point this service at the production Supabase project. This service requires its own isolated PostgreSQL database.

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
- Android app is not yet wired to these HTTP endpoints. Until integration is complete, its local demo auth remains separate.
- Production hardening still needed before real users: TLS-only deployment, secret rotation, operational monitoring, backups, abuse monitoring, and review of privacy/data-retention requirements.
