# Base Dialer — System Architecture

## 1. Project Goal
Build a minimal, reliable, "just works" open-source Android Dialer app with **zero bloat and no fancy extras** in the base implementation.

Read-only reference repositories under `references/` (never edited directly):
- `references/Ever-Dialer` — Reference for Jetpack Compose Material 3 Expressive dialer screens, `InCallService`, contacts, and call log queries.
- `references/BCR` — Reference for `InCallService` call-state lifecycle handling and call audio source behavior.

---

## 2. Layered App Architecture (Android App)
Dependencies must flow strictly downward (`ui` → `di` / `data` → `domain` → `model`):

```text
app/src/main/java/<package>/
├── model/          # Pure immutable data classes, enums, UI/call state models (zero Android dependencies)
├── domain/         # Pure formatters, T9/number matchers, immutable state reducers & contracts
├── data/           # ContentResolver & Android framework adapters (Contacts, CallLog, AudioRoute)
├── telecom/        # RoleManager default dialer helper, InCallService, CallRepository, CallNotificationManager
├── di/             # Pure Koin modules (AppModule, TelecomModule) — no Hilt
└── ui/             # Thin Jetpack Compose Material 3 screens, InCallActivity, and lightweight navigation
```

### Core Responsibilities
- **Pure Core (`model/`, `domain/`):** No `android.*` imports where avoidable (`StateFlow`, pure reducers, phone number normalization, duration formatting) so all business logic runs on the Host JVM in milliseconds.
- **Telecom Boundary (`telecom/`):** Single owner of `android.telecom.InCallService`, `Call.Callback`, audio route switching (earpiece, speaker, Bluetooth), DTMF tones, mute state, and sticky call notifications.
- **Navigation & UI (`ui/`):** Lightweight state-based screen navigation (`core-framework` / simple in-house screen state) with core tabs only: Keypad, Recents, Contacts, plus `InCallActivity`.

---

## 3. Standalone Root Audio Uplink Engine (`uplink-cli/`)
Audio uplink injection is **not** coupled into the base dialer yet and remains an isolated native tool in `uplink-cli/`:
- Talks directly to `vendor.qti.hardware.pal@1.0::IPAL/default` via `/vendor/lib64/libpalclient.so` as root (`PAL_STREAM_VOICE_CALL_MUSIC`, `type=7`, `direction=1`, `PCM114` / `Incall_Music`).
- Installed on device at `/data/adb/ksu/bin/uplink_play` and `/data/adb/ksu/bin/uplink_play.sh`.
- Any future integration with the dialer must pass through a clean interface boundary (process pipe or local socket wrapper) without mixing root shell invocation directly into Compose UI composables.
