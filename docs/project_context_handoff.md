# LLM Context Handoff — Workspace, Uplink Audio Research, Tools, Rules & Vaani State

Dense, non-human-abbreviated technical state snapshot covering everything established across this workspace (`/home/kanhaji/Projects/uplink-test`) and target device (`10.173.17.223:5555`) up to `2026-12-10T11:39+05:30`.

---

## 1. Directory & Repository Topology

Root workspace: `/home/kanhaji/Projects/uplink-test`
```text
/home/kanhaji/Projects/uplink-test/
├── docs/
│   ├── android-testing.md
│   ├── architecture.md
│   ├── coding_rules.md
│   ├── dependencies.md
│   ├── features.md
│   ├── project_context_handoff.md     (this file)
│   ├── refactoring_rules.md
│   └── unit_testing_rules.md
├── references/                         (STRICTLY READ-ONLY)
│   ├── BCR/                            (git: https://github.com/chenxiaolong/BCR.git, master @ 8c80dc6)
│   └── Ever-Dialer/                    (git: https://github.com/hari161008/Ever-Dialer.git, main @ 347c66c)
├── uplink-cli/                         (verified native root C PAL injector + wrapper)
│   ├── README.md
│   ├── install.sh
│   ├── uplink_play.c                   (555 lines)
│   └── uplink_play.sh
└── Vaani/                              (main Android dialer app project; git initialized)
    ├── .git/                           (branch: main, HEAD: 9d108cc — see §7 for remote issue)
    ├── gradle/libs.versions.toml
    ├── settings.gradle.kts
    └── app/build.gradle.kts + src/...
```

Sibling rule source (read-only reference): `/home/kanhaji/Projects/singularity`
Non-workspace scratch artifacts from hardware/binary reverse engineering:
- `/home/kanhaji/.gemini/antigravity/brain/b97e14b5-0f9a-41d0-9fdf-eee24d98ef7f/scratch/inspect/`:
  - Pulled device binaries (`7.0M` total): `audio.primary.taro.so` (`744K`), `libar-pal.so` (`3.4M`), `libpalclient.so` (`83K`), `pal-impl.so` (`87K`), `MTP_ukee_acdb_cal.acdb` (`1.4M`), `libaudiopolicymanagerdefault.so` (`739K`), `libaudiopolicyenginedefault.so` (`324K`), `libaudiopolicyservice.so` (`71B`), `android.hardware.audio@7.0-impl.so` (`209K`), `enums.so` (`67K`), `hal7util.so` (`36K`).
- `/home/kanhaji/.gemini/antigravity/brain/b97e14b5-0f9a-41d0-9fdf-eee24d98ef7f/scratch/probe/`:
  - Java probes (`javac` Android-36 + `d8` build-tools 36.0.0 -> `app_process`): `UplinkProbe.java`, `UplinkTest1.java`..`UplinkTest6.java`, `UplinkSimCall.java`, `TestRec.java` (+ `.jar` / `.class` / `cls_rec/`).
  - C probes: `scan_pal_types.c`, `test_pal.c`, `test_loopback.c`.

---

## 2. Workstation & Target Device Environment

### Workstation
- Java: OpenJDK `21.0.13.1` (`/usr/lib/jvm/java-21-openjdk`)
- Android SDK: `/home/kanhaji/Android/Sdk` (`platforms`: `android-36`, `android-37.0`; `build-tools`: `35.0.0`, `36.0.0`)
- ADB: `/usr/bin/adb`
- Git identity (`git config`): `Kanha321` / `shubh.sg321@gmail.com`

### Target Android Device
- Connection: wireless ADB `10.173.17.223:5555` (`transport_id: 3`, no USB connected)
- Identity / Build props: `product:marble_in_global`, `model:23049PCD8I`, `device:marblein`, `ro.hardware=qcom`, `ro.board.platform=taro`, `ro.boot.product.vendor.sku=ukee`, Android `17` (SDK `37`), `getenforce=Enforcing`
- Root: KernelSU -> `su -c id` = `uid=0(root) gid=0(root) groups=0(root) context=u:r:ksu:s0`
- Root PATH (`su -c 'echo $PATH'`): `/product/bin:/apex/com.android.runtime/bin:/apex/com.android.art/bin:/apex/com.android.virt/bin:/system_ext/bin:/system/bin:/system/xbin:/odm/bin:/vendor/bin:/vendor/xbin:/data/adb/ksu/bin`
- `/data` mount: `/dev/block/sda33 on /data type f2fs` (executable allowed, no `noexec`)
- KernelSU modules directory (`/data/adb/modules/`): `susfs4ksu`, `youtube-morphe-jhc`
- On-device Termux binaries (`u0_a451`, mode `0700` — run inside `su -c` or Termux UID, NOT reachable by `shell`):
  - `/data/data/com.termux/files/usr/bin/clang` (`clang-21`)
  - `/data/data/com.termux/files/usr/bin/llvm-objdump`, `llvm-nm`
  - `/data/data/com.termux/files/usr/bin/ffmpeg` (`8.0.1`, works standalone via RUNPATH inside `su -c`)
- Pre-existing `/data/local/tmp/` files (MUST NOT BE DELETED): `madbfs-root-23238.pid`, `madbfs-root-server`, `madbfs-server`, `singularity-companion.dex`, `singularity-scrcpy-server.jar`, `uplink_full.log`.
- Pre-installed BCR on device (ROM-baked, NOT in `/data/adb/modules/`):
  - APK: `/product/priv-app/bcr/bcr.apk` (`SYSTEM | PRIVILEGED | PRODUCT`, `PRIVATE_FLAG_... PRIVILEGED PRODUCT`)
  - Privapp XML: `/product/etc/permissions/privapp-permissions-com.chiller3.bcr.xml` grants `android.permission.CAPTURE_AUDIO_OUTPUT` and `android.permission.CONTROL_INCALL_EXPERIENCE` to `com.chiller3.bcr`.

---

## 3. Reverse Engineering Findings: Audio Stack & Uplink Injection

### 3.1 Why Standard Android `AudioTrack` API Fails (Framework Works, Vendor HAL Drops)
1. **Android Policy / AudioFlinger (`libaudiopolicymanagerdefault.so` + `/vendor/etc/audio/sku_ukee/audio_policy_configuration.xml`):**
   - Config declares `mixPort name="voice_tx"` (`AUDIO_OUTPUT_FLAG_NONE`, pre-opened as `AudioOut_35` I/O handle `53`) and `mixPort name="incall_music_uplink"` (`flags="AUDIO_OUTPUT_FLAG_INCALL_MUSIC"` `0x10000`, pre-opened as `AudioOut_45` I/O handle `69`), both routed to `devicePort tagName="Telephony Tx" type="AUDIO_DEVICE_OUT_TELEPHONY_TX"` (`0x10000`).
   - `AudioManager.getDevicesStatic(GET_DEVICES_OUTPUTS)` exposes `id=12 type=18` (`AudioDeviceInfo.TYPE_TELEPHONY`).
   - Disassembly of `AudioPolicyManager::getOutputForAttrInt` (`0x3e800..0x3e878`) and `isCallAudioAccessible` (`0x4c1f0`): `AUDIO_OUTPUT_FLAG_INCALL_MUSIC` (`0x10000`) is selected iff `devices.size() == 1`, `devices[0]->type() == 0x10000`, `*stream == 3` (`AUDIO_STREAM_MUSIC`) or `attr->usage == 2` (`USAGE_VOICE_COMMUNICATION`), and `mEngine->getPhoneState()` in `{2: MODE_IN_CALL, 4: MODE_CALL_SCREENING, 5: MODE_CALL_REDIRECT}`.
   - Confirmed live via `UplinkTest6`: `AudioSystem.setPhoneState(2, 0)` + `AudioTrack` (`USAGE_MEDIA`/`VOICE_COMMUNICATION`) + `setPreferredDevice(TYPE_TELEPHONY)` routed cleanly to `AudioOut_45` (`W AudioFlinger: createTrack_l(): mismatch between requested flags (00000008) and output flags (00010000)`, `Standby: no`, `Total writes: 106`, `Frames written: 101760`).
2. **Vendor Audio HAL Failure (`/vendor/lib64/hw/audio.primary.taro.so`):**
   - `StreamOutPrimary::GetOutputUseCase` (`0x736a0`), `StreamOutPrimary::GetPalStreamType` (`0x695e4`), and `StreamOutPrimary::StreamOutPrimary` (`0x751fc`) contain **no** handling for `AUDIO_OUTPUT_FLAG_INCALL_MUSIC` (`0x10000`), falling through to `mUsecase=1` (`low-latency-playback`) and `PAL_STREAM_GENERIC` (`8`).
   - `AudioDevice::FillAndroidDeviceMap` (`0x91880`) maps `0x10000` (`AUDIO_DEVICE_OUT_TELEPHONY_TX`) to `0x1` (`PAL_DEVICE_NONE`).
   - Live HAL/PAL error: `I AHAL: AudioStream: Open: 2985: Enter: OutPrimary usecase(1: low-latency-playback)` -> `PAL_STREAM_GENERIC` (`8`) + `PAL_DEVICE_NONE` (`0x1`) -> `E AHAL: AudioStream: Open: 3122: Pal Stream Open Error (ffffffea)` -> `E AHAL: AudioStream: onWriteError: 3524: write error -22 usecase(1: low-latency-playback)`.
   - Conversely, capture (`AudioRecord(VOICE_CALL)` / `VOICE_UPLINK` / `VOICE_DOWNLINK`) IS implemented in `audio.primary.taro.so`, explaining why BCR works without a root audio binary.
   - (`AudioDeviceCustom::SetParameters` `0x94ae0` still parses `"incall_music_mute"` setting field `0x424` and muting RX; `SetVoiceVolume` `0x9875c` forces voice volume `1.0` when `0x424` is set.)

### 3.2 Qualcomm PAL / AGM / ADSP Direct Path (Working Root Bypass)
- **Services & Libraries:**
  - PAL HIDL service: `vendor.qti.hardware.pal@1.0::IPAL/default` in PID `16530` (`/vendor/bin/hw/android.hardware.audio.service`)
  - Client wrapper: `/vendor/lib64/libpalclient.so` (IPC marshalling in `pal-impl.so`)
  - Server engine: `/vendor/lib64/libar-pal.so` -> `StreamInCall` + `SessionAlsaPcm` -> `libagm_pcm_plugin.so`
  - AGM service: `vendor.qti.hardware.AGMIPC@1.0-service` (PID `1503`)
  - Audio XML configs: `/vendor/etc/usecaseKvManager.xml`, `/vendor/etc/kvh2xml.xml`, `/vendor/etc/card-defs.xml`, `/vendor/etc/audio/sku_ukee/resourcemanager_ukee_mtp.xml`, `/vendor/etc/acdbdata/ukee_mtp/MTP_ukee_acdb_cal.acdb`.
- **SELinux & Linker Constraints (CRITICAL):**
  - `vendor.qti.hardware.pal::IPAL` (`u:object_r:hal_audio_hwservice:s0`) is restricted under Enforcing SELinux (`plat_sepolicy.cil`, `vendor_sepolicy.cil`, `system_ext_sepolicy.cil`): `allow hal_audio_client hal_audio_hwservice (hwservice_manager (find))` and `neverallow` for other domains. `hal_audio_client` comprises `{audioserver, bluetooth, dumpstate, system_server, vendor_voiceui_app, vendor_xpanprovider_app, mediaserver_202604, mediacodec, vendor_sxrd_vndr, vendor_audioftm, vendor_wifidisplayhalservice_qti}`. Normal apps, `priv_app` (including BCR), and `shell` cannot find `IPAL/default`. Root (`u:r:ksu:s0`) succeeds.
  - `/linkerconfig/ld.config.txt` sets `dir.unrestricted = /data/local/tmp` (line 22). Executables outside `/data/local/tmp` (e.g., `/data/adb/ksu/bin/uplink_play`) get `(default)` linker namespace blocking `/vendor/lib64/libpalclient.so` UNLESS `LD_LIBRARY_PATH` contains `/vendor/lib64` at `exec` time (`-Wl,-rpath,/vendor/lib64` alone did NOT work; pre-`dlopen` `setenv("LD_LIBRARY_PATH", ...)` + `execv("/proc/self/exe", argv)` works cleanly with zero linker warnings).
- **Verified PAL Constants & Graph Mappings:**
  - Stream types (`pal_stream_type_t`): `7` = `PAL_STREAM_VOICE_CALL_MUSIC` (`StreamInCall`, `PCM114` playback=1 capture=0, GKV `0xA1000000=0xA1000013` `Incall_Music`, CKV `0xa4000000=0xf` `Volume=Level_15`, SGID `0xb00000d6`), `11` = `PAL_STREAM_VOICE_CALL_RECORD` (`PCM113` playback=0 capture=1, GKV `0xB1000000=0xB100000C` `Incall_Record`, SGID `0xb00000d0`), `14` = `PAL_STREAM_VOICE_CALL` (TX `0xB1000007` `Voice_Call_Tx`, RX `0xA1000010` `Voice_Call_Rx`, PP `0xAF000001`, VSID `0xB3000001`).
  - Directions (`pal_stream_direction_t`): `1` = `PAL_AUDIO_OUTPUT` (`PCM_OUT = 0`), `2` = `PAL_AUDIO_INPUT` (`PCM_IN = 0x10000000`), `3` = `PAL_AUDIO_INPUT_OUTPUT`. **Passing `dir=2` to `PAL_STREAM_VOICE_CALL_MUSIC` crashes `android.hardware.audio.service` in `SessionAlsaPcm::write + 336`!**
  - VSIDs: `0x11c05000` (`VOICEMMODE1`), `0x11dc5000` (`VOICEMMODE2`), `0x12006000` (`VOICELBMMODE1`), `0x121c6000` (`VOICELBMMODE2`). HAL `AudioVoice::is_valid_vsid` (`0x9fb9c`) accepts only `0x11c05000` & `0x11dc5000`; `libar-pal.so` accepts `0x12006000` directly.
  - Device IDs verified: `2` (`PAL_DEVICE_OUT_HANDSET`), `22` (`0x16`, `PAL_DEVICE_IN_HANDSET_MIC`), `25` (`0x19`, `PAL_DEVICE_IN_WIRED_HEADSET`).
- **Exact Packed ABI (`#pragma pack(push, 1)`, 64-bit ARM64):**
  - `pal_channel_info` (`66B`): `uint16_t channels; uint8_t ch_map[64];` (`1` = FL, `2` = FR)
  - `pal_media_config` (`0x50` = `80B`): `sample_rate` (u32), `bit_width` (u32=16), `aud_fmt_id` (u32=1 `PAL_AUDIO_FMT_PCM_S16_LE`), `ch_info`, `pad` (u16)
  - `pal_stream_attributes` (`0xd8` = `216B`): `type` (`+0x00`), `info[0x2c]` (`+0x04..+0x30`; VSID u32 at `info+0x04` = `attr+0x08`; incall `record_direction` u32 at `info+0x14` = `attr+0x18`: `1`=UL_ONLY tag `0x20`, `2`=DL_ONLY tag `0x21`, `3`=UL_DL tags `0x22`/`0x23`), `flags` (`+0x30`), `direction` (`+0x34`), `in_media_config` (`+0x38`), `out_media_config` (`+0x88`)
  - `pal_buffer` (`0x48` = `72B`): `buffer` (`+0x00`), `size` (`+0x08`), `offset` (`+0x10`), `ts` (`+0x18`), `flags` (`+0x20`), `pad` (`+0x24`), `metadata_size` (`+0x28`), `metadata` (`+0x30`), `alloc_handle` (`+0x38`, **MUST be a valid open fd such as `/dev/null`**, otherwise `ipc_pal_stream_write` Binder `dup()` fails `EX_TRANSACTION_FAILED`), `alloc_size` (`+0x3c`), `alloc_offset` (`+0x40`), `pad2` (`+0x44`)
  - `pal_volume_data`: `uint32_t no_of_volpair;` (`+0x00`), `struct { uint32_t channel_mask; float vol; } volume_pair[2];` (`+0x04`, confirmed in `libpalclient.so` `0x10850..0x1085c`: `memcpy` from `x20 + 0x4`, size `no_of_volpair * 8`).
  - `pal_deinit()` at `0xd2d8` is a stub `ret`.

### 3.3 Verification Measurements (DSP Loopback + Live Cellular Call)
1. **Software HAL simulated call (`AudioSystem.setPhoneState(2,0)` + `setParameters("vsid=0x11C05000;call_state=2")`) with NO MDSP baseband call:** Opens `VOICEMMODE1p`/`c`, but `Incall_Record` & `AudioRecord` read digital zero (`rms=0.00`) because MDSP baseband call is inactive.
2. **ADSP Loopback (`PAL_STREAM_VOICE_CALL` `vsid=0x12006000` `VOICELBMMODE1`, `devs={2, 22}`, 48 kHz mono S16_LE 1000 Hz sine @ amp `16000` into `PAL_STREAM_VOICE_CALL_MUSIC`):**
   - Control (`VOICELBMMODE1` ON, NO writer): `UL_ONLY` `rms=26.58`, `tone1kHz_amp=0.17`; `DL_ONLY` `rms=3.23`, `tone1kHz_amp=0.11`; `UL_DL` `rms=55.02`, `tone1kHz_amp=0.25`.
   - Control (`vsid=0`, NO `VOICE_CALL`, writer ON): all three captures read `rms=0.00`, `tone1kHz_amp=0.00`.
   - Injected (`VOICELBMMODE1` + writer): `Incall_Record` `UL_ONLY` `rms=10961.69..11190.25`, `tone1kHz_amp=15107.34..15743.82`; `UL_DL` `rms=10682.86`, `tone1kHz_amp=14925.57`; `DL_ONLY` `rms=4565.70`, `tone1kHz_amp=2851.57` (attenuated vocoder loopback specific to `VOICELBMMODE1`).
   - Standard Android `AudioRecord` during `VOICELBMMODE1` + `VOICE_CALL_MUSIC` (`routed=18` `TYPE_TELEPHONY`): `VOICE_UPLINK` `rms=11007.85`, `tone1kHz_amp=15234.77`; `VOICE_CALL` `rms=10748.67`, `tone1kHz_amp=15059.90`.
3. **VoIP path (`MODE_IN_COMMUNICATION = 3`, `AudioRecord(VOICE_COMMUNICATION)`, `routed=15`, `PAL_STREAM_VOIP_TX` `0xB1000004`) while `VOICE_CALL_MUSIC` running:** `rms=0.42`, `tone1kHz_amp=0.02`. `Incall_Music` does NOT inject into VoIP calls (only cellular/IMS `Voice_Call_Tx`).
4. **Audio routing locality:** `StreamInCall::open` opens `PCM114` with `device count - 0` and never connects handset/speaker devices — remote caller hears injected audio in uplink (`Voice_Call_Tx`), local device produces no local playback from `PCM114` itself.
5. **Live carrier call verification (user-initiated call, `AUDIO_MODE_IN_CALL`, `mCallState=2`, `pcm32p`/`pcm33c` `TDM-LPAIF-*-TERTIARY`):**
   - `uplink_play --tone 880 -d 3 -v 0.8` -> `288000` bytes (`3.00s`), `StreamInCall` 20 ms paced writes (`1920B`).
   - `uplink_play --tone 880 -d 5 -v 1.0` -> `480000` bytes (`5.00s`), `AGM`/`gsl` opened `Incall_Music` (`sgid b00000d6`) with `ret 0` across open/config/prepare/start/stop/close. User confirmed remote party heard the tone over the live call.

---

## 4. Created Root Uplink Tool (`uplink-cli/`)

Workspace files: `/home/kanhaji/Projects/uplink-test/uplink-cli/`
On-device installed paths (KernelSU `$PATH`):
- `/data/adb/ksu/bin/uplink_play` (`18464B`, `-rwxr-xr-x`, root-owned)
- `/data/adb/ksu/bin/uplink_play.sh` (`2554B`, `-rwxr-xr-x`, root-owned)

Capabilities in `uplink_play.c`:
- Root enforcement (`getuid()` / `geteuid() == 0`) + pre-`dlopen` self `execv("/proc/self/exe", argv)` setting `LD_LIBRARY_PATH=/vendor/lib64` & `UPLINK_REEXEC=1` (preserves stdin pipes cleanly with zero linker warnings).
- Inputs: RIFF/WAVE 16-bit PCM mono/stereo (`parse_wav_header`, supports non-seekable stdin), `--raw` S16_LE (`-r <hz>` default `48000`, `-c <1|2>` default `1`, file or `-`), `--tone <hz> [-d <sec>]` sine generator (`amp 16000`).
- Controls: `-v <0.0..1.0>` (`pal_stream_set_volume`), `-l <N>` loops (`0` = infinite on seekable file), `--chunk-ms <10..200>` (default `20`), `-q`, clean `SIGINT`/`SIGTERM` teardown (`pal_stream_stop` + `pal_stream_close`).
- Wrapper `uplink_play.sh`: passes `--tone`/`--raw`/`-`/`.wav`/`.pcm` directly to `uplink_play`; decodes compressed audio (`.mp3`, `.m4a`, `.ogg`, `.opus`, `.flac`, etc.) via `/data/data/com.termux/files/usr/bin/ffmpeg` (`-f s16le -ac 1 -ar 48000 -`) piped into `uplink_play --raw -`.
- Verified after final edits: `vol=1.0` (`UL_ONLY` `15234.72`), `vol=0.25` (`3882.80`), `uplink_play.sh` MP3 pipe (`240000B`), 48k mono WAV `-l 2`, 48k stereo WAV, 16k mono WAV, `SIGINT` exit `0`.
- Device left clean (`Phone state: AUDIO_MODE_NORMAL`, `mMode=0`, `/data/local/tmp/` cleared of probe files).

### Important Gap If Adapting `uplink_play` For Full-Duplex AI / Gemini Live Bridge Later
- Current `uplink_play.c` uses blocking `fread()` (`read_exact`) in 20 ms synchronous chunks with no TX silence-fill when idle and no runtime flush/barge-in command. For real-time conversational AI (downlink -> Gemini Live -> uplink): add non-blocking TX ring buffer (zero-fill silence on underrun) + flush control command on barge-in + concurrent `PAL_STREAM_VOICE_CALL_RECORD` (`type=11`, `dir=2`, `rec_dir=2` `DL_ONLY` on `PCM113`) or `AudioRecord(VOICE_DOWNLINK)` (never `VOICE_CALL` to avoid echo loop) + physical mic mute (`setMicrophoneMute` / dialer mute).

---

## 5. Cloned Read-Only Reference Repositories (`references/`)

1. **`references/BCR`** (`https://github.com/chenxiaolong/BCR.git`, `master` @ `8c80dc6`):
   - `RecorderInCallService.kt`: binds `android.telecom.InCallService` using `CONTROL_INCALL_EXPERIENCE`, filters `com.android.phone`, tracks `Call.STATE_ACTIVE` / `HOLDING` / `DISCONNECTING` / `DISCONNECTED`.
   - `AudioSource.kt` & `RecorderThread.kt`: uses `AudioRecord` with `VOICE_CALL`, `VOICE_UPLINK`, `VOICE_DOWNLINK` via `CAPTURE_AUDIO_OUTPUT`.
   - `app/magisk/` (`service.sh`, `boot_common.sh`, `customize.sh`): Magisk/KernelSU module scripts (`RemoveHardRestrictionsKt` via `app_process`, SELinux label restore).
2. **`references/Ever-Dialer`** (`https://github.com/hari161008/Ever-Dialer.git`, `main` @ `347c66c`, Gradle root `Pdialer`):
   - Modules: `:app`, `:recorder`, `:networkswitch`, `:hiddenapi`.
   - `app/build.gradle`: `compileSdk=36`, `minSdk=26`, `ExperimentalMaterial3ExpressiveApi`, Kotlin `2.3.21`, Jetpack Compose, KSP `2.3.9`. Bundles Dialer + Ever SMS + call recording (`Shizuku` / `recorder`) + contact notes. Use strictly as read-only reference.

---

## 6. Project Rules & Documentation Created (`docs/`)

Adapted from `/home/kanhaji/Projects/singularity` (`AGENTS.md`, `.agents/rules/workspace_rules.md`, `docs/*.md`, `android/gradle/libs.versions.toml`):
- **`docs/architecture.md`:** Layering `model -> domain -> { data, telecom } -> di -> ui`; thin `ui/`, isolated `telecom/` (`RoleManager.ROLE_DIALER`, `TelecomManager`, `InCallService`), `uplink-cli/` kept decoupled until explicitly integrated.
- **`docs/coding_rules.md`:** One-way dependency flow; **Koin** (`koin-android`, `koin-androidx-compose`, NO Hilt/Dagger); lightweight custom nav (`core-framework` / simple state nav, NOT heavy Jetpack Navigation); centralized constants; typed errors; `CATEGORY_CALL` reserved strictly for pinned call banners, transient alerts auto-decay with bumped channel IDs; **NO automatic `git add`/`commit`/`push`/`reset`/`checkout` unless explicitly requested** (use `core:`, `feat:`, `fix:` prefixes when committing); `references/` strictly read-only.
- **`docs/refactoring_rules.md`:** **150-line production threshold** per Kotlin/C file; thin orchestrator + subcomponents split pattern; exemptions (`// allow-large-file (reason: ...)`) for tests, static lookup tables, sealed enums, cohesive DSP/parsers.
- **`docs/unit_testing_rules.md` & `docs/android-testing.md`:**
  - TDD + **Host JVM First** (`app/src/test/`) via `JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=/home/kanhaji/Android/Sdk ./gradlew testDebugUnitTest`.
  - Test stack aligned with Singularity: `junit`, `truth`, `kotlinx-coroutines-test` (`MainDispatcherRule`), `turbine`, `koin-test` (`KoinTest`).
  - Test naming: `<function>_<condition>_<expectedResult>` with AAA pattern.
  - Fake interfaces (`ContactsRepository`, `CallLogRepository`, `CallController`, `DialerRoleChecker`) before Android framework implementations.
  - **CRITICAL BANS:** Never run `adb shell input` (`tap`, `swipe`, `keyevent`, `text`), never run `adb screencap` / `exec-out screencap`, never auto-dial real contacts. User-driven live tests + `adb logcat` inspection only.
- **`docs/dependencies.md` & `docs/features.md`:** Full dependency matrix (`depends`, `optdepends`, `makedepends`, Android permissions) + base dialer scope (Keypad, Recents, Contacts, minimal `InCallService` + `InCallActivity` only; explicitly NO SMS/recording/notes/bloat in base dialer) + `uplink-cli/` record.

---

## 7. Main Project (`Vaani/`) Current State & Immediate Action Items

- **Location:** `/home/kanhaji/Projects/uplink-test/Vaani`
- **Template Configuration (`Vaani/app/build.gradle.kts` & `Vaani/gradle/libs.versions.toml`):**
  - `namespace = "com.kanhaji.vaani"`, `applicationId = "com.kanhaji.vaani"`
  - `compileSdk = release(37)`, `minSdk = 31`, `targetSdk = 37`, `sourceCompatibility = VERSION_11`
  - `agp = "9.5.3"`, `kotlin = "2.2.10"`, `composeBom = "2026.02.01"`
  - Currently only default template dependencies (`core-ktx`, `lifecycle-runtime-ktx`, `activity-compose`, Compose UI/Material3, `junit`, `androidx-junit`, `espresso-core`) and stock `MainActivity` ("Hello Android!").
  - `MainActivity.kt` has `windowSoftInputMode="adjustResize"` in `AndroidManifest.xml`; NO permissions, NO `InCallService`, NO Koin, NO `truth`/`turbine`/`kotlinx-coroutines-test`/`koin-test` added yet.
- **Git Status of `Vaani/` (IMPORTANT DISCREPANCY TO FIX NEXT):**
  - Branch: `main` (renamed from `master`)
  - Local commit: `9d108cc` (`core: initialize Vaani Android project`, 44 files, `1061` insertions; local `local.properties` / `.gradle/` ignored via `.gitignore`)
  - **Remote mismatch:** `origin` is currently set to `https://github.com/kanhaji/Vaani.git`, whereas user requested **`https://github.com/kanha321/Vaani.git`**. Previous push exited `128` (`remote: Repository not found`). Before pushing (when user asks), fix remote URL via `git remote set-url origin https://github.com/kanha321/Vaani.git` and verify remote repo exists on GitHub.
- **Next Planned Phase:** Once Git remote push is settled, design & TDD-implement the minimal base dialer inside `Vaani` (`model` -> `domain` -> `data` -> `telecom` -> `di` -> `ui`) following `docs/`, verifying `./gradlew testDebugUnitTest` cleanly at each step before any device install/test.
