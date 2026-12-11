# Vaani — System Architecture

## 1. Project Goal
Build a minimal, reliable, "just works" open-source Android Dialer app with **zero bloat and no fancy extras** in the base implementation.

Read-only reference repositories under `references/` (never edited directly):
- `references/Ever-Dialer` — Reference for Jetpack Compose Material 3 Expressive dialer screens, `InCallService`, contacts, and call log queries.
- `references/BCR` — Reference for `InCallService` call-state lifecycle handling and call audio source behavior.

---

## 2. Applications and navigation

The `Vaani/` Gradle project builds `:dialer` (`com.kanhaji.vaani.dialer`), `:contacts` (`com.kanhaji.vaani.contacts`), and `:messages` (`com.kanhaji.vaani.messages`). Each APK initializes its own Koin graph, app storage, and Android role as applicable. `:suite-ui` supplies the shared core-framework shell, default appearance, and reusable Vaani components. `:suite-routes` supplies the route contract, Android fallback intents, and shared contacts and phone-number code.

Companion routes use a versioned, explicit intent targeting the owning package. The exported V1 entry activity has that package’s signature permission. All three APKs in a suite build use the same signing certificate. Public launchers use standard Android intents and open UI for the requested action. Each app performs provider operations under its own permissions. Only vDialer accesses its call artifact files or manages calls through Telecom. Contact details open vDialer recents for the selected contact’s numbers.

The temporary `:app` migration APK keeps the installed application ID `com.kanhaji.vaani`. The legacy app and vDialer compile the same transfer source. Export from the old app and import in vDialer use Android’s document picker. Contacts, call history, and system messages already live in Android providers. vDialer reads the archive to restore available recordings, transcripts, and non-secret settings.

## 3. Layered app architecture
Dependencies must flow strictly downward (`ui` → `di` / `data` → `domain` → `model`):

```text
app/src/main/java/<package>/
├── model/          # Pure immutable data classes, enums, UI/call/Gemini state models (zero Android deps)
├── domain/         # Pure formatters, T9/number matchers, AudioResampler, GeminiProtocol, contracts
├── data/           # ContentResolver & KSafe repositories (Contacts, CallLog, Gemini settings)
├── telecom/        # RoleManager default dialer helper, InCallService, CallController, RootCallAudioBridge
├── ai/             # OkHttpGeminiLiveClient, LocalAudioMonitor, AiCallSessionOrchestrator, relay
├── di/             # Pure Koin modules (vaaniModules) — no Hilt
└── ui/             # Jetpack Compose Material 3 screens, InCallActivity, VaaniSettingsScreen
```

### Core Responsibilities
- **Pure Core (`model/`, `domain/`):** No `android.*` imports where avoidable (`StateFlow`, pure reducers, phone number normalization, duration formatting) so all business logic runs on the Host JVM in milliseconds.
- **Telecom Boundary (`telecom/`):** Single owner of `android.telecom.InCallService`, `Call.Callback`, audio route switching (earpiece, speaker, Bluetooth), DTMF tones, mute state, and sticky call notifications.
- **Navigation & UI (`ui/`):** Lightweight state-based screen navigation (`core-framework` / simple in-house screen state) with Recents as vDialer’s home and an inline keypad below the call cards. The Contacts button opens vContacts or the system contacts app.

---

## 4. Root Audio Engine & Gemini Live Bridge (`uplink-cli/`)
Audio capture and uplink injection run in isolated native C tools invoked only behind `CallAudioBridge` (`RootCallAudioBridge`), never directly from Compose UI:
- `uplink_play` (`/data/adb/ksu/bin/uplink_play`): standalone CLI injector opening `PAL_STREAM_VOICE_CALL_MUSIC` (`type=7`, `direction=1`, `PCM114` / `Incall_Music`).
- `vaani_audio_bridge` (`/data/adb/ksu/bin/vaani_audio_bridge`): full-duplex native daemon opening `PAL_STREAM_VOICE_CALL_RECORD` (`type=11`, `direction=2`, `DL_ONLY` 48 kHz mono decimated 3:1 to 16 kHz) and `PAL_STREAM_VOICE_CALL_MUSIC` (`type=7`, `direction=1`, 48 kHz mono ring buffer with `CMD_FLUSH`) over a UID-0 verified abstract `LocalServerSocket`.
- `OkHttpGeminiLiveClient` connects over WebSocket (`BidiGenerateContent`), resamples `24 kHz -> 48 kHz` via `AudioResampler`, and coordinates mute/hangup teardown through `AiCallSessionOrchestrator`.
