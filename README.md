# MohAI-Next

Android-first rebuild of MohAI. The legacy repository remains an archive and reference only.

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
- Verified Gradle Wrapper for reproducible builds on Linux/macOS and Windows.
- Presentation/domain separation with database-independent repository contracts.
- Arabic starter home screen and local chat/settings screens.
- Local SQLite chat thread/message storage and local preferences storage.
- User-started Android system overlay with explicit special-access permission, visible foreground notification, drag handle, and close/stop controls.
- The user-supplied rigged GLB model is packaged at `app/src/main/assets/models/mohai-main-rigged.glb` and rendered in both the 3D preview and the floating overlay through SceneView.
- The overlay provides the model's five embedded clips: Idle, Wave, Walk, Dance, and Talk. The overlay uses a dedicated resumed lifecycle owner for its independent WindowManager view tree.
- Renderer initialization tries Vulkan and falls back to OpenGL when Vulkan is unavailable.
- CI runs unit tests, Android emulator UI tests, Android lint, and debug APK assembly. The floating companion test checks model loading, animation selection, drag behavior, and close behavior. The floating companion test captures paired screenshots and checks for visible pixel changes for all five clips; the screenshots are included in CI test artifacts.
- AI provider contract only; no provider is contacted and no API key is bundled.
- Camera placement geometry and unit tests; this is not a live camera or AR implementation.
- Privacy and architecture documentation.

## Known model limitations

- The current Talk clip moves the head and upper body; the GLB does not contain a jaw/mouth rig or lip-sync morph targets.
- The current Walk clip animates the limbs in place; it does not contain root translation for walking across the screen.
- These are model/animation asset limitations, not missing button handlers. Convincing speech synchronization and travelling locomotion require an improved rigged model or new animation data.
- Emulator CI does not replace verification on a physical Android device.

## Planned product capabilities

- Improve the character rig with facial/jaw animation, expression support, and speech synchronization.
- Add controlled locomotion/path movement for the floating companion.
- Opt-in wake phrase using on-device speech recognition where supported, with a visible foreground notification and stop control.
- Moments camera with in-app preview, on-device face/body tracking, and optional companion compositing.
- Optional account, database, and Android–Windows sync behind local-first repository boundaries.
- Windows support as a later client, without forcing the Android app to depend on cloud services.

## Build

Requirements: JDK 21 and Android SDK Platform 36 with Build Tools 36.0.0.

Linux/macOS:

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
```

Windows:

```bat
gradlew.bat testDebugUnitTest
gradlew.bat lintDebug
gradlew.bat assembleDebug
```

The wrapper downloads the pinned Gradle 9.6.0 binary distribution and verifies its published SHA-256 checksum.

## Engineering rules

1. Feature work happens on `develop`; `main` is the stable baseline.
2. Toolchain and production dependencies are pinned; preview dependencies are excluded from release paths.
3. Domain logic remains independent of Android, Compose, SQL, and cloud vendors.
4. Critical state transitions and domain behavior receive automated tests.
5. Every change must pass CI build, unit tests, Android emulator tests, and lint before it is considered verified.
6. Device-only behavior must be tested on a real Android device before being called complete.
7. Legacy files are not copied wholesale; only reviewed behavior and assets may be reused.

## Current status

The floating 3D companion now loads the rigged GLB model in the Android emulator, exposes its five embedded animation clips, and passes the existing overlay load/drag/close smoke test. The emulator CI includes frame-to-frame pixel comparisons for all five clips; the latest workflow result is the source of truth for whether each clip visibly moves. A successful emulator build is available from the GitHub Actions artifacts; physical-device installation and verification are still required.

No AI provider is connected; microphone wake phrase, live Moments camera, accounts, and cloud sync remain incomplete.
