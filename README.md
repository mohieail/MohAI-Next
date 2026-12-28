# MohAI-Next

Android-first rebuild of MohAI. This is a clean project; the legacy repository remains an archive and reference only.

## Product principles

- Local-first: the app must remain useful without creating an account.
- Optional future accounts, database, and Android–Windows synchronization.
- No paid AI model, provider, or media service without explicit consent.
- No secrets in source control, app resources, BuildConfig, or localStorage.
- Camera and microphone are opt-in, permission-gated, and visibly active.
- Arabic and English support, accessibility, and low-cost operation are first-class requirements.

## Implemented foundation

- Native Android app using Kotlin and Jetpack Compose.
- Pinned Android, Kotlin, Compose, and Gradle versions.
- Presentation/domain separation with database-independent repository contracts.
- Arabic starter home screen.
- Draggable in-app companion bubble with hide/show controls and tap greeting.
- User-started Android system overlay with explicit special-access permission, drag support, and visible close control.
- Local SQLite chat thread/message storage and local preferences storage; database work runs on an IO dispatcher, with input validation and transactional message writes.
- The existing user-supplied rigged GLB model is packaged under `app/src/main/assets/models/` and loaded by a SceneView-based in-app 3D preview. The preview exposes the model's Idle, Wave, Walk, Dance, and Talk clips. The preview is not yet integrated into the system overlay.
- Local chat and settings screens wired to the on-device repositories.
- AI provider contract only; no provider is contacted and no API key is bundled.
- Pure companion state reducer and unit tests for hide/show, drag, and wake phrase state.
- Wake-phrase text matching for Arabic and English variants. This is not microphone listening.
- Camera companion placement geometry and unit tests. This is not a live camera or AR implementation.
- CI workflow for unit tests, Android lint, and debug APK build.
- Privacy and architecture documentation.

## Planned product capabilities

- Integrate the in-app 3D model renderer safely into the system overlay, including Android view/Compose lifecycle handling and device verification.
- Opt-in wake phrase using on-device speech recognition where supported, with a visible foreground notification and stop control.
- Real 3D character, skeletal animation, expressions, and speech synchronization.
- Moments camera with in-app preview, on-device face/body tracking, and optional companion compositing.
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

Foundation, local repositories, local chat/settings screens, a draggable 2D system overlay, and an in-app SceneView 3D model preview are implemented on develop. CI run 58 passed unit tests, Android lint, and debug APK assembly; its `mohai-next-debug` artifact was uploaded. The APK and overlay/3D behavior still require installation and verification on a physical Android device. The 3D model is not yet running inside the system overlay. No AI provider is connected; microphone wake phrase, live Moments camera, accounts, and cloud sync remain incomplete.
