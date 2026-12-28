# MohAI-Next

Android-first rebuild of MohAI. This is a clean project; the legacy repository remains an archive and reference only.

## Product principles
- Local-first: the app must remain useful without creating an account.
- Optional future accounts, database, and Android–Windows synchronization.
- No paid AI model, provider, or media service without explicit consent.
- No secrets in source control, app resources, BuildConfig, or localStorage.
- Camera and microphone are opt-in, permission-gated, and visibly active.
- Arabic and English support, accessibility, and low-cost operation are first-class requirements.

## Current foundation
- Native Android with Kotlin, Jetpack Compose, and a pinned Gradle version catalog.
- Layered package boundaries for presentation, domain, data, and Android platform adapters.
- Repository contracts designed to allow local persistence now and database/cloud implementations later.
- Initial Arabic Compose home screen and testable wake-phrase text matcher.
- GitHub Actions workflow for unit tests, Android lint, and debug APK builds.

## Planned product capabilities
- Draggable floating 3D companion with an in-app hide control and explicit wake-phrase listening.
- Interactive greetings, expressions, voice response, and animation state management.
- Moments camera with in-app preview, on-device face tracking, and optional companion compositing.
- Local chats and settings first; optional account, database, and sync later.
- Windows support as a later client, without forcing the Android app to depend on cloud services.

## Engineering rules
1. Feature work happens on develop; main is the stable baseline.
2. Toolchain and production dependencies are pinned; preview dependencies are excluded from release paths.
3. Domain logic remains independent of Android, Compose, SQL, and cloud vendors.
4. Critical state transitions and domain behavior receive automated tests.
5. Every change must pass CI build, unit tests, and lint before it is considered verified.
6. Device-only behavior must be tested on a real Android device before being called complete.
7. Legacy files are not copied wholesale; only reviewed behavior and assets may be reused.

## Milestones
1. Foundation and CI.
2. Local data layer and chat foundations.
3. Floating companion: permissions, drag, hide/show, wake phrase, and lifecycle.
4. 3D model runtime and animation pipeline.
5. Moments camera: face-aware placement, compositing, capture, and export.
6. Optional accounts, database, and synchronization.
7. Privacy, accessibility, device testing, and release hardening.

## Status
Foundation scaffold in progress. Planned capabilities above are not represented as completed features.