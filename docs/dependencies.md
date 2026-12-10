# Dependencies & Environment Catalog

Complete record of build-time, runtime, optional, and hardware/system dependencies for this project. Update immediately whenever any new library, tool, permission, or system bridge is introduced.

---

## 1. Workstation Build Environment (`makedepends`)
| Dependency | Verified Version / Path | Purpose |
|---|---|---|
| **OpenJDK** | `21.0.13.1` (`/usr/lib/jvm/java-21-openjdk`) | Gradle JVM toolchain (`JAVA_HOME`) |
| **Android SDK** | `/home/kanhaji/Android/Sdk` (`android-36`, `android-37.0`, build-tools `35.0.0`, `36.0.0`) | Android compilation, `d8`, `adb` |
| **Gradle** | Wrapper (`./gradlew`, AGP 9.x / Kotlin 2.2+ / Compose BOM) | Android app build & JVM test runner |

---

## 2. Base Dialer App Dependencies (`depends`)
Planned core libraries aligned with local workspace stack (no Hilt / annotation-processing DI):
- **Kotlin & Coroutines:** `kotlinx-coroutines-android`
- **Jetpack Compose + Material 3:** `androidx-compose-bom`, `androidx-compose-ui`, `androidx-compose-material3`, `androidx-activity-compose`, `androidx-lifecycle-viewmodel-compose`, `androidx-core-ktx`
- **Dependency Injection:** `io.insert-koin:koin-android`, `koin-androidx-compose`
- **Unit Testing (`testImplementation`):** `junit`, `truth`, `kotlinx-coroutines-test`, `turbine`, `koin-test`, `koin-test-junit4`
- **UI Testing (`androidTestImplementation`, when needed):** `androidx-junit`, `androidx-compose-ui-test-junit4`, `androidx-compose-ui-test-manifest`

---

## 3. Standalone Uplink CLI (`uplink-cli/`) Dependencies
| Category | Tool / Library | Purpose |
|---|---|---|
| **makedepends** | `/data/data/com.termux/files/usr/bin/clang` (`clang-21`) | On-device arm64 compilation of `uplink_play.c` via `uplink-cli/install.sh` |
| **depends (Runtime)** | `/vendor/lib64/libpalclient.so` + `vendor.qti.hardware.pal@1.0::IPAL/default` | Qualcomm PAL HIDL client for opening `PAL_STREAM_VOICE_CALL_MUSIC` (`PCM114`) |
| **optdepends (Runtime)** | `/data/data/com.termux/files/usr/bin/ffmpeg` (`8.0.1`) | Optional wrapper decoding in `uplink_play.sh` for MP3/M4A/OGG/OPUS/FLAC inputs |

---

## 4. Android Permissions & Hardware / Root Requirements
### Base Dialer App Permissions
- `RoleManager.ROLE_DIALER` (Default Dialer registration for full `InCallService` binding)
- `android.permission.CALL_PHONE` — initiate calls via `TelecomManager`
- `android.permission.READ_PHONE_STATE` — SIM / phone account selection
- `android.permission.READ_CONTACTS` — display contact names/numbers
- `android.permission.READ_CALL_LOG` / `WRITE_CALL_LOG` — show recent call history
- `android.permission.MANAGE_OWN_CALLS` / `BIND_INCALL_SERVICE` (on `InCallService` declaration)
- `android.permission.POST_NOTIFICATIONS` / `USE_FULL_SCREEN_INTENT` — incoming and ongoing call notifications
- `android.permission.MODIFY_AUDIO_SETTINGS` — earpiece / speaker / Bluetooth audio routing during calls

### Target Device Hardware & Privilege Notes (`marblein`)
- **SoC / Platform:** Qualcomm `taro` (`ukee` SKU), PAL + AGM + ADSP audio stack (`Incall_Music` on `PCM114`).
- **Root (`KernelSU` `u:r:ksu:s0`):** Required **only** by `uplink-cli/` (`/data/adb/ksu/bin/uplink_play`) because Enforcing SELinux restricts `hal_audio_hwservice` (`vendor.qti.hardware.pal::IPAL`) to `hal_audio_client` domains. The base dialer app itself runs as a normal unprivileged default-dialer app.
