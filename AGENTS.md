# Project Vaani working rules

## Scope and sources

- Vaani is an Android suite with three APKs. vDialer owns calls, Gemini, and call artifacts. vContacts owns contact management. vMessages owns SMS/MMS. Use the same core-framework design and these engineering rules across all app and shared modules. Use suite routes for cross-app screens and Android intents for fallback. Consult the current code to understand the implementation.
- Before writing production code or proposing structural changes, consult the project specifications in `docs/`. Use `architecture.md`, `coding_rules.md`, `refactoring_rules.md`, `unit_testing_rules.md`, and `android-testing.md` for engineering conventions. Use `features.md` and `dependencies.md` for the capability and dependency records. Use `project_context_handoff.md` as historical context for the device and native audio research. Verify current paths, Git state, dependencies, and implementation against the workspace.

## Architecture and coding

- Keep `model` and `domain` in pure Kotlin. Put Android provider and storage access in `data`, and keep Android call lifecycle, audio routing, DTMF, and call notifications in `telecom`. Keep native cellular audio I/O behind `CallAudioBridge` and Gemini session coordination in `ai`.
- Use constructor injection and Koin for wiring. Keep Compose screens focused on rendering and dispatching events, with ViewModels coordinating state. Use the existing Material 3 and `core-framework` navigation. Keep shell commands, Android provider queries, and Telecom calls out of composables.
- Give each production file one responsibility and keep it within 150 lines. Extract cohesive subcomponents and keep screen and service entry points thin. Tests are exempt. For cohesive C/DSP/parsers, static mapping tables, or sealed hierarchies that need more room, add `// allow-large-file (reason: ...)` at the top. Centralize shared constants and use typed results and errors.
- Reserve `CATEGORY_CALL` for pinned incoming and ongoing call notifications. Follow `docs/coding_rules.md` for transient alerts and bump channel IDs when channel behavior changes.

## Testing

- Write deterministic host JVM tests before or alongside feature logic. Use fakes for Android and hardware boundaries. Use Arrange / Act / Assert and `<function>_<condition>_<expectedResult>` names. Use the existing coroutine test helpers and keep Koin graph verification current when wiring changes.
- Run `./gradlew testDebugUnitTest` from `Vaani/` before device verification. Use the Java and Android SDK paths in `docs/android-testing.md` as applicable. Reserve device tests for behavior that needs Android or hardware.
- Device verification is user-driven. Use `adb logcat` to observe manual steps. Never use `adb shell input`, ADB screen captures, or automated real calls. Preserve unrelated files already on the device.

## Workspace and docs

- Keep project edits inside `Project_Vaani` and treat `references/` as read-only. Preserve existing work. Only run Git commands that change state when explicitly requested. Use a concise single-line `core:`, `feat:`, or `fix:` message when asked to commit.
- Update `docs/dependencies.md` when introducing a library, tool, permission, or system requirement. Keep `docs/features.md` as the current capability and scope record. Record completed features there and keep changelog and troubleshooting notes elsewhere.
