# Groups and channels port plan

Branch: `experiment/tgport-7k29`  
Telegram Android upstream: `4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7`  
Status: implementation and CI complete; physical-device acceptance pending.

## Reused Telegram Android patterns

- `ChatUsersActivity.java` and `Cells/ManageChatUserCell.java` were reviewed for the member list hierarchy, avatar/name/subtitle layout, role labeling and contextual member actions.
- `TelegramConversationComponents.kt` provides the shared Compose member row and role badge.
- The tightly coupled Telegram BaseFragment, MessagesController, TLRPC, account/session and MTProto member-management stack is not imported. All data and actions remain on Rozhinagram's Supabase repository/RPC path.

## Implemented functionality

1. Member list and role presentation for owner, admin and member.
2. Owner-controlled promotion/demotion, member removal, ownership transfer and granular group-admin permissions.
3. Admin hierarchy: group admins cannot manage other admins; owner cannot be removed/demoted.
4. Invite generation, expiry and max-use constraints, joining by invite, pending join request review.
5. Public group/channel search and explicit preview before joining.
6. Private group exclusion from public search; invitation remains the access path.
7. Channel subscriber composer is hidden; server RLS also blocks subscriber message insertion.

## Channel role contract

The current deployed Supabase schema intentionally has no separate channel-admin role. A channel owner is the only publisher; historical channel `admin` memberships are normalized to `member`. Do not add a channel-admin role or change this contract without a separate backend migration and explicit product decision. The UI text and server policy currently match this owner-only publishing contract.

## Authorization boundary

- `TelegramConversationRules.kt` only controls client affordances and has unit tests.
- Supabase RLS and SECURITY DEFINER RPCs remain authoritative for posting, role changes, invites and join requests.
- No backend schema or migration change was needed in this port slice.

## Verification

- CI run: https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524
- Code commit: `4bf487a389d3a67e3436b776851561c23c7c19cd`
- `build-and-test`: success
- `backend-auth-validation`: success
- Debug artifact: https://github.com/amzlearn644-arch/AMZ/actions/runs/52755258524/artifacts/18243675391
- Artifact size: 29,449,983 bytes
- SHA-256: `5925f8e29b493bb0db61076c38040d8895eb5ab5a52ad2037a2ad2617574796e`

## Remaining pre-release checks

- Two real accounts and at least two devices: owner, admins with different permission sets, and ordinary member.
- Attempt restricted operations both through UI and direct RPC.
- Expired and max-use invite links; approve/reject join requests.
- Verify public search vs private invisibility and preview-before-join.
- Verify subscriber cannot post in a channel and owner can.
- RTL, accessibility, rotation, sign-out/sign-in and cache/session boundary checks.
