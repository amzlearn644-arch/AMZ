# Supabase security review — 2026-12-30

Scope: read-only inspection of the existing Supabase project `jpimozrtiganabybumcp` for the TGPORT-7K29 continuation. No SQL, schema, policy, Auth, Storage, or data changes were made by this review.

## Project state

- Project status: `ACTIVE_HEALTHY` (EU West, PostgreSQL 17).
- Existing project and data are retained. No reset, truncate, or new Supabase project was used.
- Security Advisor snapshot: 43 authenticated `SECURITY DEFINER` findings, 2 RLS-enabled tables without policies, and Leaked Password Protection disabled.

## RLS tables without policies

The two findings are:

- `public.active_chat_sessions`
- `public.expired_media_cleanup_queue`

Both tables have RLS enabled. The grants inspected through `information_schema.role_table_grants` show only `postgres` and `service_role`; neither `anon` nor `authenticated` has direct table grants. The service role has SELECT on `active_chat_sessions`, and the service role has the worker-facing CRUD grants on `expired_media_cleanup_queue`.

Assessment: the advisor's no-policy INFO findings are consistent with server-only tables rather than a demonstrated client-accessible RLS bypass. Keep RLS enabled. Do not add broad policies just to silence the advisor. Revisit only if the intended client access model changes.

## SECURITY DEFINER first-pass review

The 43 Advisor findings are not, by themselves, proof of exploitable access. The inspected function metadata shows:

- Functions use an empty `search_path` configuration (`search_path = ''`).
- The authenticated-callable functions inspected are generally scoped with `auth.uid()`, membership checks, ownership checks, or `private.has_conversation_permission(...)`.
- Service-only routines such as account-deletion helpers are granted to `service_role`, not `authenticated`.
- Trigger/worker routines inspected are not granted to `authenticated`.
- `public.get_public_channel_preview(uuid, integer)` is an intentional public-preview candidate: it only selects non-expired, non-deleted messages from a channel where `is_public = true`, with a maximum result limit of 30. Its unauthenticated behavior should remain explicit and be covered by tests.

Representative authorization paths reviewed include message deletion, direct-chat deletion, poll state, profile view, invite joining, public channel/group joining, device registration/revocation, scheduled messages, member moderation, administrator role changes, ownership transfer, topic management, and message pinning.

This is a first-pass static review, not a complete penetration test. The 43 functions still need a test matrix exercising unauthenticated calls, a non-member, a normal member, an admin with and without each permission, and the owner. In particular, keep the group/channel role boundaries and direct-chat deletion semantics covered by regression tests.

Do not blanket-revoke EXECUTE, change all routines to SECURITY INVOKER, or remove required RPC grants: that can break the client and is not a valid remediation without a per-function access model.

## Auth setting

Security Advisor reports Supabase Auth Leaked Password Protection is disabled. This is an Auth configuration setting, not a SQL/RLS change. It remains outstanding and must be enabled in the existing project's Auth password/security settings by an authorized project administrator. No Auth setting was changed during this review.

## Next verification gates

1. Build a per-function authorization test matrix for all 43 Advisor entries.
2. Add/retain regression tests for public channel preview and private group/channel access.
3. Enable Leaked Password Protection in the existing Supabase project.
4. Re-run Security Advisor and verify the resulting findings without weakening RLS or required RPC access.
5. Keep real-device, two-account, Realtime, media, and Pushy validation separate from CI build success.

## References

- Supabase Security Advisor: https://supabase.com/dashboard/project/jpimozrtiganabybumcp/advisors/security
- RLS guidance: https://supabase.com/docs/guides/database/postgres/row-level-security
- Auth password security: https://supabase.com/docs/guides/auth/password-security#password-strength-and-leaked-password-protection
- Telegram Android upstream licensing and porting obligations are tracked in `TELEGRAM_UPSTREAMS.md` and `THIRD_PARTY_NOTICES.md`.
