# AfiliShop native safe redesign batch

> **Branch canônica para Codemagic e APK de teste:** `fix/native-build-safe-2026-09-17`
>
> Não usar `main` como linha de build do APK nativo enquanto esta branch segura continuar sendo a referência.

This branch contains the native Android-only redesign and interaction work for the next preview build.

- Home and product detail remain light; other routes use dark chrome and black Android system bars.
- Profile is compact/dark/responsive with verification and VIP presentation.
- Video footer is solid black, creator identity/verification is restored, interaction rail is raised, and audio disc is present.
- Single tap pauses/resumes; double tap likes and restarts the large orange heart animation.
- Feed audio can be carried into the native Publish flow for local media composition.
- VIP entry/plans/assistant visual flow is simplified.
- IA AfiliShop keeps the safe-branch visual design and now greets by time of day + first name, responds to simple conversation naturally, accepts long Mercado Livre affiliate links and reuses the submitted link during validation.
- Native chat includes the approved dark/orange layout plus search, pin, mute, block/unblock, clear, report, gallery, camera and audio flows.
- Splash is adaptive, shows a real animated loading bar and preloads the app behind it. The crashing WebP was removed in favor of the stable PNG artwork.
- FCM `SERVICE_NOT_AVAILABLE` is treated as an optional push-service failure: the app keeps opening normally, retries are throttled, and manual retry remains available in settings.
- Typography scales for compact phones, regular phones and larger screens.
- Version target currently present on this branch: **1.4.19 (30)**.
- Codemagic workflow on this branch: **AfiliShop Android - APK de teste seguro**.

Reusable-audio owner permission SQL is prepared under `supabase/sql/` but must not be treated as deployed while the connected Supabase project is inactive.

No TWA changes are part of the native UI work.
