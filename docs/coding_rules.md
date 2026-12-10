# Base Dialer — Coding Rules

Standing coding standards for this workspace, adapted from Singularity project rules. Consult before adding modules, dependencies, or features.

---

## 1. Mandatory Pre-Action Alignment
Before writing production code or proposing structural changes, consult all markdown specs in `docs/`:
1. `docs/architecture.md` — Layering, Telecom boundaries, and component isolation.
2. `docs/coding_rules.md` — Dependency flow, DI, error handling, and Git discipline.
3. `docs/refactoring_rules.md` — 150-line file threshold and splitting guidelines.
4. `docs/unit_testing_rules.md` — Unit test placement, fakes, and naming rules.
5. `docs/android-testing.md` — Host JVM TDD setup and strict ban on ADB input/screencaps.
6. `docs/dependencies.md` — Dependency catalog (`depends`, `optdepends`, `makedepends`, Android/device requirements).
7. `docs/features.md` — Scope and implemented capabilities catalog.

---

## 2. One-Way Dependency Direction
```text
model  →  domain  →  { data, telecom }  →  di  →  ui
```
- **`model/`** and **`domain/`** contain pure Kotlin models, interfaces, formatters, and state reducers with zero Android `Context`, `ContentResolver`, or Compose dependencies.
- **`data/`** and **`telecom/`** implement repository/system interfaces (`ContactsRepository`, `CallLogRepository`, `CallController`).
- **`ui/`** renders state and dispatches user actions. Composables never run direct shell commands, raw `ContentResolver` queries, or `TelecomManager` calls.
- **`di/`** wires dependencies with **Koin** (`koin-android`, `koin-androidx-compose`). Never introduce Hilt, Dagger, or kapt/ksp DI codegen.

---

## 3. File-Level Rule: One File, One Job
- Prefer focused, single-purpose files over monoliths (<= 150 production lines per `docs/refactoring_rules.md`).
- Centralize shared constants (notification channels, request codes, log tags, timeouts) in dedicated constants files rather than duplicating literals.
- Define explicit typed result/error models per domain (`sealed interface` / `Result<T>`) instead of silently swallowing exceptions or passing untyped error strings.

---

## 4. Navigation, Notifications & UI Conventions
- **UI Framework:** Kotlin + Jetpack Compose with Material 3 (`core-framework` / simple custom navigation rather than heavyweight Jetpack Navigation Component).
- **Notifications:**
  - Reserve `CATEGORY_CALL` strictly for active/incoming call notifications that are meant to stay pinned until answered or ended.
  - For transient alerts, use `CATEGORY_EVENT` or `CATEGORY_REMINDER` with `IMPORTANCE_HIGH`, `.setTimeoutAfter(...)`, and `.setFullScreenIntent(..., true)`.
  - Bump notification channel IDs (e.g., `calls_v2`) whenever altering channel importance or behavior, because Android caches channel configuration.

---

## 5. Git & Workspace Discipline (CRITICAL)
- **NO AUTOMATIC GIT MODIFICATIONS:** Never run `git add`, `git commit`, `git push`, `git reset`, `git checkout`, `git rebase`, or `git stash` unless explicitly asked by the user.
- **Commit Format (when requested):** Concise single-line commits using conventional prefixes:
  - `"core: <message>"`
  - `"feat: <message>"`
  - `"fix: <message>"`
- **Workspace Isolation:** Keep all edits inside `/home/kanhaji/Projects/uplink-test`. Treat `references/` (`Ever-Dialer`, `BCR`) strictly as read-only references.
- **Docs Maintenance:**
  - Update `docs/dependencies.md` whenever a new library, CLI tool, permission, or system dependency is introduced.
  - Keep `docs/features.md` strictly as a current capability/scope record (never a changelog or bug-fix log).
