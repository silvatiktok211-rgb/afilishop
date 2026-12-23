# AfiliShop

AfiliShop is an actively developed commerce and social video platform with a native Android application and web backend.

## Project scope

The project includes product discovery, affiliate commerce, social video, messaging, live streaming and moderation. The Android client uses Kotlin and Jetpack Compose; the backend integrates Supabase.

## Development with OpenAI Codex

According to the project maintainer, OpenAI Codex has been used during the development and maintenance of AfiliShop, including while the repository was private. Existing development branches provide public references to the historical workflow:

- [`codex/android-video-feed-v1.4.2`](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-video-feed-v1.4.2)
- [`codex/android-social-chat-v1.4.7`](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-social-chat-v1.4.7)
- [`codex/fix-video-engagement-concurrency`](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/fix-video-engagement-concurrency)
- [`codex/android-v1.3.5-native-google`](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-v1.3.5-native-google)
- [`codex/recover-complete-android-v1.4.13`](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/recover-complete-android-v1.4.13)

These branch names document areas of development associated with the Codex workflow; they do not independently establish authorship of every change or confirm that every branch was merged. Continued access to Codex would support maintenance, testing, documentation and improvements that can benefit contributors to the open-source project.

## Open-source learning guide: what developers can study

AfiliShop is a cross-platform case study in combining affiliate commerce, a social video network and live experiences with a shared backend. Rather than a single isolated demo, it offers a development history covering the interactions between client UI, media, authentication, backend services and data consistency.

| Area | What developers can learn | Source or historical reference |
| --- | --- | --- |
| Native Android | Kotlin/Jetpack Compose UI, navigation, session handling and mobile interaction patterns | [Android development history](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/recover-complete-android-v1.4.13) |
| Vertical video feeds | Feed presentation, playback workflows and video discovery | [Video feed branch](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-video-feed-v1.4.2) |
| Engagement | Handling concurrent engagement updates and persistent interactions | [Concurrency branch](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/fix-video-engagement-concurrency) |
| Social messaging | Integrating chat and social interactions into a mobile client | [Social chat branch](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-social-chat-v1.4.7) |
| Authentication | Native Google sign-in and mobile authentication integration | [Google sign-in branch](https://github.com/silvatiktok211-rgb/afilishop/tree/codex/android-v1.3.5-native-google) |
| AI-assisted discovery | Preserving verified content topics in search while avoiding unnecessary embedding payloads | [Search topics commit](https://github.com/silvatiktok211-rgb/afilishop/commit/d9739397454c3548097454e5f2250da0be7a3cf3), [payload guard](https://github.com/silvatiktok211-rgb/afilishop/commit/610f4a20b03eca5aebbec500900aa995142f1462) |
| AI service integration | Maintenance of AI gateway dependencies | [Gateway maintenance](https://github.com/silvatiktok211-rgb/afilishop/commit/fa198744f7c2a01d36d118357d87e076692498f1) |
| Live animated gifts | SVGA gift catalog integration, transparent animation media, soundtracks and media revisions | [SVGA catalog](https://github.com/silvatiktok211-rgb/afilishop/commit/4815be0ce23b7cf99fac597342347889edbed577), [transparent animation](https://github.com/silvatiktok211-rgb/afilishop/commit/4c64ea97cd1ae5147b02b9b4fcdd627ed4752b71) |
| Transactional backend operations | Idempotent web/mobile requests, transactional gift delivery and consistency | [Transactional gift RPC](https://github.com/silvatiktok211-rgb/afilishop/commit/d7cb723d2b56005f68212daa6b08ce413c6df4a8) |
| Web and commerce | React/Vite dependency structure and integration of commerce with social features | [Web package manifest](https://github.com/silvatiktok211-rgb/afilishop/blob/main/package.json) |

### How the community can benefit

- Learn from concrete implementation history, including fixes and trade-offs rather than only finished examples.
- Study how mobile and web clients coordinate shared backend operations, media and user interactions.
- Identify reusable patterns for live gift delivery, search payload optimization, authentication and social video interfaces.
- Contribute documentation, isolated examples, regression tests, accessibility improvements, localization and performance fixes.

### Suggested contribution roadmap

Potential community-facing work includes standalone examples for live gift playback and transactional delivery, a guide to video discovery and search, and reproducible local development instructions using synthetic data. These are proposed improvements, not claims that standalone packages or tutorials already exist.

The references above point to existing branches and commits; historical branches may not reflect the current main branch. Feature completeness, runtime behavior, dependency licensing and deployment safety should be independently verified before reuse. No external adoption or production readiness is claimed.

## Project status and community

AfiliShop is maintained by [silvatiktok211-rgb](https://github.com/silvatiktok211-rgb). The repository is public and recently adopted AGPL-3.0-only for its original source code. External adoption is not yet documented here.

- [Commit history](https://github.com/silvatiktok211-rgb/afilishop/commits/main/) — maintenance activity.
- [Issues](https://github.com/silvatiktok211-rgb/afilishop/issues) — bug reports and feature proposals.
- [Pull requests](https://github.com/silvatiktok211-rgb/afilishop/pulls) — proposed contributions.

New contributors can start with documentation corrections, reproducible bug reports or accessibility suggestions. Discuss implementation changes before submitting a pull request. Use isolated development environments and never production credentials or real user data.

## Development and contributions

Community feedback, reproducible bug reports and feature suggestions are welcome through [GitHub Issues](https://github.com/silvatiktok211-rgb/afilishop/issues). See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md).

## Licensing

AfiliShop original source code is licensed under the GNU Affero General Public License v3.0 only (AGPL-3.0-only); see [LICENSE](LICENSE). Existing third-party licenses and notices remain applicable. No trademark rights, production credentials, user data or administrative access are granted. Contributions are welcome under the same license.

Production credentials, user data and administrative access are not provided. Community adoption metrics are not asserted.
