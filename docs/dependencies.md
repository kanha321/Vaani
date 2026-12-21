# Dependencies & Environment Catalog

Complete record of build-time, runtime, optional, and hardware/system dependencies for this project. Update immediately whenever any new library, tool, permission, or system bridge is introduced.

---

## 1. Workstation Build Environment (`makedepends`)
| Dependency | Verified Version / Path | Purpose |
|---|---|---|
| **OpenJDK** | `21.0.13.1` (`/usr/lib/jvm/java-21-openjdk`) | Gradle JVM toolchain (`JAVA_HOME`) |
| **Android SDK** | `/home/kanhaji/Android/Sdk` (`android-36`, `android-37.0`, build-tools `35.0.0`, `36.0.0`) | Android compilation, `d8`, `adb` |
| **Android NDK** | `27.2.12479018` (r27c) via SDK Manager | Builds the packaged `arm64-v8a` cellular audio bridge targeting Android API 31 |
| **Gradle** | Wrapper (`./gradlew`, AGP `9.3.2` / Kotlin `2.2.10` / Compose BOM `2026.02.01`) | Android app build & JVM test runner |

---

## 2. Android Suite Dependencies (`depends`)

- **Contact instructions:** vContacts uses the suite's Room and KSP versions for a separate private database excluded from backup and device transfer. A read-only provider uses `com.kanhaji.vaani.contacts.permission.READ_INSTRUCTIONS` with signature protection and accepts queries only from vDialer.
- **Scheduled calls (vDialer):** AndroidX Room 2.8.4 with KSP 2.3.10 stores schedules and reminder history. The database is excluded from Android backup and device transfer.
- **Scheduled call permissions:** `SCHEDULE_EXACT_ALARM` for user-approved reminders, `RECEIVE_BOOT_COMPLETED` for alarm reconciliation, and runtime `RECORD_AUDIO` for a foreground Gemini rehearsal.
- **Personal Vaani Assistant voice input (vDialer):** Requires an Android on-device speech recognition service and an installed language model for speech input. On Android 13 and later, Vaani checks installed variants of the preferred language and can request a missing offline model. Uses the existing microphone permission and a package visibility query for Android speech recognition. Typed input works without a recognizer.

- **Contact resolution (vDialer):** Uses Android ICU transliteration, provider-normalized phone numbers, on-device recognition bias strings on Android 13+, and Room schema v3 for local aliases and resolution history. Phonetic normalization and word-level edit-distance scoring with adjacent transpositions use pure Kotlin. Existing contact and call-history permissions supply names and local ordering.

Core libraries aligned with `singularity` and `core-framework` (no Hilt / annotation-processing DI):
- **Shared Core Framework (`includeBuild("../../core-framework")`):** `com.github.kanha321:core-framework`, `com.github.kanha321:feature-settings` (provides `core:common`, `core:storage` / KSafe, `core:theme`, `core:designsystem`, `core:shell`, `core:navigation` / Navigation 3, `core:ui-components`, `core:update`, and `SettingsScreen`)
- **Kotlin & Serialization:** `kotlinx-coroutines-android`, `kotlinx-serialization-json` (with `kotlin-serialization` plugin for Navigation 3 routes)
- **Jetpack Compose + Material 3:** `androidx-compose-bom`, `androidx-compose-ui`, `androidx-compose-foundation`, `androidx-compose-material3` (`1.5.0-beta02`), `androidx-compose-material-icons-extended`, `androidx-activity-compose`, `androidx-lifecycle-runtime-compose`, `androidx-lifecycle-viewmodel-compose`, `androidx-core-ktx`
- **Dependency Injection:** `io.insert-koin:koin-android`, `koin-androidx-compose` (`4.2.2`)
- **Networking / Gemini Live WebSocket:** `com.squareup.okhttp3:okhttp` (`5.3.2`, aligned with `core-framework`'s Ktor OkHttp engine)
- **MMS PDU codec (vMessages only):** `com.klinkerapps:android-smsmms:5.2.6` supplies PDU types, parsing, composition and provider persistence. vMessages uses Android `SmsManager` for sending and downloading and its own scoped FileProvider for PDU exchange.
- **Unit Testing (`testImplementation`):** `junit`, `truth`, `kotlinx-coroutines-test`, `turbine`, `koin-test`, `koin-test-junit4`, `com.squareup.okhttp3:mockwebserver` (`5.3.2`)
- **UI Testing (`androidTestImplementation`, when needed):** `androidx-junit`, `androidx-compose-ui-test-junit4`, `androidx-compose-ui-test-manifest`

---

## 3. Standalone Uplink CLI (`uplink-cli/`) Dependencies
| Category | Tool / Library | Purpose |
|---|---|---|
| **makedepends** | `/data/data/com.termux/files/usr/bin/clang` (`clang-21`) | On-device arm64 compilation of `uplink_play.c` and `vaani_audio_bridge.c` via `uplink-cli/install.sh` |
| **depends (Runtime)** | `/vendor/lib64/libpalclient.so` + `vendor.qti.hardware.pal@1.0::IPAL/default` | Qualcomm PAL HIDL client for opening `PAL_STREAM_VOICE_CALL_MUSIC` (`PCM114`, uplink) and `PAL_STREAM_VOICE_CALL_RECORD` (`DL_ONLY`, downlink) |
| **depends (RMX1921 runtime)** | `/system/lib64/libtinyalsa.so` and ALSA card 0 | KernelSU Next bridge uses MultiMedia9 playback and the vendor HAL's MultiMedia1 capture route for SIM 1 |
| **optdepends (Runtime)** | `/data/data/com.termux/files/usr/bin/ffmpeg` (`8.0.1`) | Optional wrapper decoding in `uplink_play.sh` for MP3/M4A/OGG/OPUS/FLAC inputs |

---

## 4. Android Permissions & Hardware / Root Requirements
### Base Dialer App Permissions
- `RoleManager.ROLE_DIALER` (Default Dialer registration for full `InCallService` binding)
- `android.permission.INTERNET` — Gemini Live WebSocket (`BidiGenerateContent`) connection
- `android.permission.CALL_PHONE` — initiate calls via `TelecomManager`
- `android.permission.READ_PHONE_STATE` — SIM / phone account selection
- `android.permission.ANSWER_PHONE_CALLS` — answer incoming calls cleanly
- `android.permission.READ_CONTACTS` / `WRITE_CONTACTS` — display, create, edit, favorite, and delete contacts in-app
- `android.permission.READ_CALL_LOG` / `WRITE_CALL_LOG` — show and delete recent call history
- vMessages requests `ROLE_SMS` and the `READ_SMS`, `SEND_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, and `RECEIVE_WAP_PUSH` permissions. Its delivery receivers and respond-via-message service require the respective Android broadcast/service permissions.
- vContacts owns `WRITE_CONTACTS`. vDialer owns call-log read/write access. vDialer and vMessages can read contacts for phone-number lookups with user permission.
- Each suite APK declares its own signature permission for the V1 companion activity. Build corresponding APKs with the same signing certificate.
- `android.permission.MANAGE_OWN_CALLS` / `BIND_INCALL_SERVICE` (on `VaaniInCallService` declaration)
- `android.permission.POST_NOTIFICATIONS` / `USE_FULL_SCREEN_INTENT` — incoming and ongoing `CallStyle` notifications
- `android.permission.FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_PHONE_CALL` — ongoing `VaaniInCallService` foreground lifecycle
- `android.permission.MODIFY_AUDIO_SETTINGS` / `WAKE_LOCK` / `VIBRATE` — earpiece / speaker / Bluetooth routing and in-call screen wake behavior

### Target Device Hardware & Privilege Notes (`marblein`)
- **SoC / Platform:** Qualcomm `taro` (`ukee` SKU), PAL + AGM + ADSP audio stack (`Incall_Music` on `PCM114`).
- **Root (`KernelSU` `u:r:ksu:s0`):** Required to install and run the native cellular audio bridge because Enforcing SELinux restricts `hal_audio_hwservice` (`vendor.qti.hardware.pal::IPAL`) to `hal_audio_client` domains. The vDialer APK includes the bridge and installs it to `/data/adb/ksu/bin/vaani_audio_bridge` using Android’s shell and `su`. The Termux compiler listed above is for the separate CLI workflow.

- vDialer uses Room schema v6 for call observations, the paged call history index, recording metadata, and private reference files. The reference importer uses Android’s document picker and a scoped read grant. A non-exported AndroidX FileProvider serves app-private audio; external recordings retain their Storage Access Framework document URIs.
