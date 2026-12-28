# Architecture

## Direction

MohAI-Next follows a local-first, layered architecture. The initial Android app is deliberately kept in one Gradle module while package boundaries are established. This avoids premature multi-module build complexity; stable boundaries can later be extracted into Gradle modules without changing feature behavior.

## Dependency direction

Presentation -> Domain <- Data -> Platform adapters

- **Presentation** owns Compose screens, UI state, and user interaction.
- **Domain** owns use cases, entities, validation, and repository contracts. It must not depend on Android, Compose, a database vendor, or a network client.
- **Data** implements repository contracts and coordinates local persistence, remote APIs, and synchronization.
- **Platform** owns Android-specific capabilities such as permissions, camera, audio, overlay windows, and secure key storage.
- **Features** group user-facing capabilities (chat, companion, moments, settings) while depending on domain contracts rather than concrete storage.

## Persistence strategy

1. Local storage is the initial source of truth.
2. Repositories expose domain models, not Room entities or remote DTOs.
3. A future Room database is introduced behind repository implementations.
4. Optional account and cloud sync are introduced behind separate remote data sources.
5. Sync must define conflict resolution, retry, deletion/tombstone behavior, and account isolation before it is enabled.
6. Database schema migrations and backup/restore tests are required before production data is stored.

## Security boundaries

- No API secrets in source code, resources, BuildConfig, localStorage, or committed files.
- Provider credentials should be stored in Android Keystore-backed encrypted storage when a direct client key is explicitly configured; production shared credentials require a server-side gateway.
- Paid model selection and paid media generation remain disabled unless the user has explicitly consented and the consent is recorded.
- Camera and microphone are requested only at the point of use, with visible active indicators and clear stop controls.
- Overlay permission is separate from microphone permission and must be explained before Android settings are opened.
- Network traffic uses TLS; cleartext traffic is disabled by default.
- Logs must not include prompts, tokens, private images, audio, or credentials.

## Future database readiness

Repository contracts are the stable boundary. The app can start with in-memory or file-backed implementations, then adopt Room locally and a remote database later without letting UI code depend on SQL tables or a cloud vendor. Remote sync is optional and must never be required to open local projects or chats.
