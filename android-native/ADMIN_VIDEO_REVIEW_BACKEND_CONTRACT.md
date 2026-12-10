# Manual video review — pending backend contract

The Android UI uses the existing confirmed label read on `video_safety_labels` and calls a new RPC. This document is a proposed contract, not a deployed migration. Do not enable production until the official Lovable Cloud backend is inspected and tested.

## RPC
`admin_review_video_safety(_video_id uuid, _source_url text, _expected_labels text[], _labels text[], _decision text, _note text) returns boolean`

- Authenticate an active administrator server-side using the existing authoritative role mechanism; deny non-admins and anonymous calls. Never grant direct client writes to safety labels or service-role credentials.
- Validate allowed manual labels: ai_generated, age_18, dangerous_activity, sensitive_conflict. Preserve unrelated system labels. Compare the current label set with _expected_labels; reject stale revisions and bind the decision to the current trusted media identity/hash, not just a client-provided URL. Reject media replacements and unverified provenance as required by the existing policy.
- Validate a 5–1000 character reason and decision classify, approve or deactivate. Classify must not implicitly publish. Approve must never bypass primary prohibited-content, account, age, restricted-media, or other publication eligibility checks. Deactivate must use existing audited moderation behavior. Any +18 label change must enforce the existing restricted playback mechanism atomically; reject rather than weaken access if that mechanism is unavailable. Use existing label/notification infrastructure and audit previous/new labels, actor, media revision, reason and decision. Return true only after committed success.
- Keep AI recommendations separate from human decisions. Manual marking of AI origin requires a documented basis; visual suspicion alone is not proof. Do not activate the secondary worker merely to support manual review.
- Test authenticated admin, ordinary user/anonymous denial, concurrent edits, stale/replaced media, restricted adult access, prohibited content, deactivation and approval, audit and website/Android consistency. Verify real readback. A missing RPC or failed request must remain visible as failure in the Android app.

## Owner-authorized test build — 2026-12-10

Build the unificado preview (version 1.4.24, code 45) from the latest branch with SQL 05–08 RPC integration, viewer advisories and reduced recommendation priority. This is a test build: public adult playback, final approval and the redesigned admin mockup are not completed. No production deployment or automatic adult-content release is authorized.
