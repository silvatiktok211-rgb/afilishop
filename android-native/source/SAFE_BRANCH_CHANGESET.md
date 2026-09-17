# AfiliShop native safe redesign batch

This branch contains the native Android-only redesign and interaction work for the next preview build.

- Home and product detail remain light; other routes use dark chrome and black Android system bars.
- Profile is compact/dark/responsive with verification and VIP presentation.
- Video footer is solid black, creator identity/verification is restored, interaction rail is raised, and audio disc is present.
- Single tap pauses/resumes; double tap likes and restarts the large orange heart animation.
- Feed audio can be carried into the native Publish flow for local media composition.
- VIP entry/plans/assistant visual flow is simplified.
- Typography scales for compact phones, regular phones and larger screens.
- Version target: 1.4.12 (23).

Reusable-audio owner permission SQL is prepared under `supabase/sql/` but must not be treated as deployed while the connected Supabase project is inactive.

No TWA changes are part of the native UI work.
