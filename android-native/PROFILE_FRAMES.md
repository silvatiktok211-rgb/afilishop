# Native profile frames — draft integration

This change continues `feat/smart-app-safe-2026-09-19` from
`bdd48a9e12c53ea13dc3caff340e409cddfc4b7d`. PR #71 must remain draft.

## Delivered code and artwork

- 20 individually generated illustrated overlays matching the reference themes:
  five per level (Iniciante, Aprendiz, Veterano, Lendário).
- Both masculine and feminine styles at every level. The gallery filters are
  aesthetic choices; they do not restrict anyone by account gender.
- Transparent center and background. Original generated PNGs remain unchanged;
  the APK uses 512px lossless WebP exports, approximately 3.82 MiB in total.
- Profile menu → Moldura de perfil, also reachable through Editar perfil →
  Escolher moldura. Users can preview every frame, apply an unlocked frame, or
  remove a selection after the server integration is activated.
- Shared avatar rendering in own/public profiles, video creators, video and
  product comments, conversation headers/message avatars, inbox, and new-chat
  profile search. Online dots and photo-upload controls remain separate.
- The photo and frame are separate layers; changing a frame never edits or
  reuploads the profile photo. Each image has its own photo positioning metadata.
- A separate repository batches visible avatar IDs (up to 100), reuses in-memory
  entries for five minutes, and avoids polling. It is not part of splash readiness
  or Home loading. Missing optional endpoints cause plain-avatar fallback and
  stop automatic frame requests for that app session. Explicit retry is available.
- Unknown or locked selections fall back to a plain avatar. Saves require a
  confirmed server response; a failed request is not reported as a successful save.

## Pending activation — no remote database changes performed

The existing profile schema has no frame field. `supabase/sql/profile_frames.sql`
is a reviewable, **unapplied** setup script, outside automatic migrations.
Until applied, the gallery provides previews and explains that the feature is
unavailable; saving and public synchronization are not active.

The optional script creates its own private catalog and selections tables, with
RLS enabled and no direct client table access. Two narrow invoker RPC wrappers
read public cosmetic data or select a frame for `auth.uid()`. Private definer
functions use an empty search path, enforce the catalog/level and reject inactive
profiles. Read batches only return users present in `profiles_public`. No existing
profile projection, subscription, authentication, chat, or RLS policy is changed.
Keep `profile_frames_private` outside the exposed Data API schemas.

**Unlock rule is provisional, not user-confirmed:** free → level 1; valid active
subscription tier 1 → level 2, tier 2 → level 3, tier 3+ → level 4. Higher levels
include lower-level choices. Expired subscriptions fall back to level 1, and
reads suppress previously selected frames above the current level. These levels
grant no paid feature access. The rule is isolated in
`profile_frames_private.current_level`; it should be confirmed before deployment.

## Validation and remaining gates

- Run `python android-native/scripts/verify-profile-frame-contract.py`: verifies
  identical native/server IDs and unlock levels, both styles per level, and each
  packaged image mapping. Passed during preparation.
- Every exported file was decoded and checked for 512px dimensions and transparent
  center/corners; WebP pixel data was compared with the resized source. All 20 passed.
- New JUnit tests cover cumulative unlocks, downgrade, malformed/unknown selections,
  removal, and style availability. They still require an Android CI run.
- Local Gradle could not start because `gradle-8.11.1-bin.zip` could not be downloaded
  (`Network is unreachable`; curl also timed out). No APK, Kotlin compile, Android
  lint, instrumented test, or device layout verification is claimed.
- The SQL has not been applied or executed against a database. In a staging project,
  test anonymous reads, authenticated selection/removal, disallowed higher-level
  frames, expired subscriptions, forged IDs, suspended profiles, account switching,
  network failures, and persistence after restart before production activation.
- Home, Premium filtering, banner timing/audio, direct-video navigation logic,
  public cache, splash, publication, authentication, payments, and messaging transport
  files are unchanged by this patch. Only avatar UI calls are replaced in chat/feed.

Asset generation subjects and export details: `PROFILE_FRAME_ASSET_PROMPTS.md`.
