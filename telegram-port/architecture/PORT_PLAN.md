# TGPORT-7K29 implementation plan

## Phase 0 — source and build audit
- [x] Pin official Telegram Android source as a submodule.
- [x] Record license and upstream notices.
- [x] Inspect pinned README, root Gradle settings and core module build file.
- [x] Identify MTProto, Firebase and native-build coupling.
- [ ] Recursive clone and verify all nested submodules locally.
- [ ] Establish upstream build baseline in a clean environment.

## Phase 1 — clean Rozhinagram shell
- [ ] Add a new standalone Android application module with unique application ID.
- [ ] Set launcher label to Rozhinagram and use Rozhinagram-owned icon/assets.
- [ ] Keep module isolated from production app modules and signing.
- [ ] Add local-only mock data source and no network fallback.

## Phase 2 — presentation extraction
- [x] Trace first-level ChatActivity and DialogsActivity dependencies; record blockers in UPSTREAM_DEPENDENCY_AUDIT.md.
- [ ] Trace reusable leaf view components and their dependency closure.
- [ ] Select the smallest reusable UI component slices.
- [ ] Replace TLObject/controller inputs with presentation models.
- [ ] Port chat list, conversation, composer, reply and media surfaces incrementally.
- [ ] Validate Persian RTL, emoji ordering, multiline input and keyboard behavior.

## Phase 3 — service adapters
- [ ] Implement repository interfaces with local fake implementations.
- [ ] Implement Supabase adapters only after isolated backend approval.
- [ ] Implement Pushy adapter only after isolated backend approval.
- [ ] Verify foreground/background notification behavior and in-chat suppression.

## Phase 4 — verification
- [ ] Unit tests for repository contracts and message ordering.
- [ ] UI tests for RTL and composer/emoji interactions.
- [ ] Lifecycle tests: cold start, background, force-stop and process recreation.
- [ ] Media cache and upload/download tests.
- [ ] Build signed experimental APK with a new experimental key.
- [ ] Publish only to the experimental branch/release after GPL compliance review.

Production app, production Supabase and production releases remain out of scope.
