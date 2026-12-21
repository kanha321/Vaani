# Sending custom audio into a cellular uplink on Realme XT

This document describes the native audio injection implementation for the Realme XT (RMX1921), Qualcomm SDM710, in the sources inspected on 21 December 2026. Its companion document, [uplink-injection.md](uplink-injection.md), describes the Qualcomm PAL route on the Poco F5.

The Realme XT implementation opens a dedicated Qualcomm ALSA playback endpoint as root. It enables the mixer control `Incall_Music Audio Mixer MultiMedia9` and opens ALSA card 0, PCM device 27, with a 48 kHz mono signed 16-bit configuration through `/system/lib64/libtinyalsa.so`. The Qualcomm DSP mixes the resulting playback into the existing SIM 1 cellular voice transmit path. The remote participant receives the custom PCM through the active modem voice session.

The native implementation resides in `uplink-cli/realme_xt_audio.c` and `uplink-cli/vaani_audio_bridge.c`. A producer supplies PCM through a framed Unix domain socket. The backend writes the samples through TinyALSA, maintains continuous playback during pauses, and restores the mixer controls when the injection session ends.

## 1. Signal path

Uplink is the direction from the local phone to the remote participant. The Realme XT has a dedicated in-call music mixer in the Qualcomm DSP graph. Custom audio can enter that mixer through the MultiMedia9 playback endpoint during an active cellular call.

```mermaid
flowchart TD
    Source[Custom audio file or generated samples] --> PCM[48 kHz mono S16_LE PCM]
    PCM --> Socket[Abstract Unix domain socket]
    Socket --> Ring[Native TX ring buffer]
    Ring --> Worker[20 ms TX worker]
    Worker --> Periods[Four 5 ms PCM writes]
    Periods --> TinyALSA[libtinyalsa.so]
    TinyALSA --> PCM27["/dev/snd/pcmC0D27p · MultiMedia9"]
    PCM27 --> DSP[Qualcomm ADSP Q6ASM playback]
    DSP --> Mixer[Incall_Music DSP mixer]
    Mic[Physical microphone] --> Voice[VoiceMMode1 transmit path]
    Voice --> Mixer
    Mixer --> Modem[SIM 1 VoLTE modem TX]
    Modem --> Remote[Remote participant]
```

The ALSA PCM device handles playback samples. The mixer control connects that playback endpoint to the in-call transmit graph. Both are required. Opening PCM device 27 alone establishes a playback endpoint, while the enabled mixer route supplies its destination within the voice graph.

The cellular session continues to supply the negotiated voice codec and carrier transport. The 48 kHz input rate describes the DSP playback interface. Actual end-to-end call bandwidth and delay depend on the negotiated voice codec, DSP processing, network, and remote telephone.

## 2. Hardware, software, and scope

The original hardware investigation and the current native sources establish the following target.

| Property | Recorded value |
|---|---|
| Device | Realme XT, RMX1921 |
| Android device property | `ro.product.device=RMX1921` |
| Qualcomm platform | `ro.board.platform=sdm710` |
| Tested build | Android 15, `AP4A.250105.002` |
| Native executable ABI | AArch64 / arm64-v8a |
| Legacy audio HAL examined | `/vendor/lib/hw/audio.primary.sdm710.so` |
| Runtime TinyALSA library | `/system/lib64/libtinyalsa.so` |
| Root environment during investigation | KernelSU Next |
| Tested cellular transport | SIM 1 Jio VoLTE |
| Active SIM 1 voice session ID | `0x11c05000` |
| ALSA playback endpoint | Card 0, device 27, subdevice 0 |
| ALSA PCM ID | `MultiMedia9 (*)` |

On 21 December 2026, read-only inspection of the connected Realme XT confirmed the device and platform properties, Android version, arm64 ABI, existence of the TinyALSA library, and the MultiMedia9 playback node. The installed native bridge's `--check` returned exit status 0. The PCM endpoint was closed at the time of inspection. The live delivery evidence in this document comes from the earlier user-driven call and tone tests.

The supported implementation is scoped to SIM 1. The source explicitly rejects an active SIM 2 transmit route. Availability of similarly named SIM 2 mixer controls is hardware research evidence only.

Root execution supplies access to the mixer and PCM device nodes. The root manager and SELinux policy must allow those operations. Compatibility is dependent on the actual firmware, audio driver, device nodes, TinyALSA ABI, and mixer definitions.

## 3. Why the legacy Qualcomm ALSA path is used

The Realme XT vendor audio HAL exposes a legacy Qualcomm in-call music use case. The earlier investigation traced a routing mismatch between the standard Android telephony output path and that use case.

### 3.1 Audio policy routing

The researched Android build loaded `/vendor/etc/audio_policy_configuration_a2dp_offload_disabled.xml`. Its direct in-call music output definition carried the flags `AUDIO_OUTPUT_FLAG_DIRECT AUDIO_OUTPUT_FLAG_INCALL_MUSIC`. It declared a mono channel mask, and the active `Telephony Tx` device route listed only `voice_tx` as a source.

The corresponding HAL implementation required the in-call music flag to select its in-call music use case. In the framework playback experiment, preferred-device routing reached `voice_tx` with `AUDIO_OUTPUT_FLAG_NONE`, selecting a different HAL use case. The remote participant heard silence.

The observed fallback HAL route selected the AFE proxy playback use case and attempted mixer paths named `voice-tx`, `afe-proxy-playback afe-proxy`, and `afe-proxy-playback`. The researched mixer path XML lacked those entries.

An additional test adjusted the audio policy to expose the in-call music output with a stereo channel mask and connect it to Telephony Tx. The observed framework route still selected the generic voice output. The direct ALSA implementation therefore uses the existing mixer control and PCM endpoint directly, with the installed vendor configuration intact.

### 3.2 HAL reverse engineering

The following observations came from disassembly of the researched 32-bit legacy vendor HAL. Addresses refer to the exact binary examined during that investigation.

| Symbol or address | Observed behavior |
|---|---|
| `adev_open_output_stream`, `0x3c4a0` | Selects playback use cases based on device and output flags. |
| `0x3d040` | Tests the in-call music flag, `0x10000`. |
| `0x3dc40–0x3dc4c` | In-call music output checks for stereo mask 3 or unspecified mask 0. |
| `voice_extn_check_and_set_incall_music_usecase`, `0x93b10` | Checks in-call music feature enablement and searches active voice sessions. |
| `pcm_config_incall_music`, virtual address `0xb3ee8` | Contains the native in-call music PCM configuration. |

The HAL selects use case 50 for the researched SIM 1 active session and use case 51 for the secondary voice session with VSID `0x11dc5000`. Its internal in-call music PCM configuration specifies one channel, 48,000 Hz, signed 16-bit PCM, 240 frames per period and two periods.

The direct ALSA backend uses mono PCM at that device boundary and a four-period buffer, previously verified with the same hardware. The HAL's framework output channel-mask requirements and the PCM endpoint's hardware configuration are separate interfaces.

The mixer definitions observed in `/vendor/etc/mixer_paths_i2s.xml` associate the `incall_music_uplink` path with the named MultiMedia9 mixer control. This supplies the mapping needed to reach the DSP voice graph directly.

## 4. Preparing custom audio

### 4.1 Fixed PCM format

The socket-fed Realme XT backend uses the following format throughout its transmit path.

```text
Sample rate       48,000 samples per second
Channels          1
Sample format     signed 16-bit PCM
Byte order        little-endian
Bytes per frame   2
Bytes per second  96,000
```

A signed sample occupies two bytes and ranges from -32768 to 32767. For example, a value of 1000 is `0x03e8`, represented by bytes `e8 03`.

The byte count for a duration is

```text
bytes = duration_seconds × sample_rate × channel_count × bytes_per_sample
```

| Duration | Mono frames | PCM bytes |
|---|---:|---:|
| 5 ms | 240 | 480 |
| 10 ms | 480 | 960 |
| 20 ms | 960 | 1,920 |
| 40 ms | 1,920 | 3,840 |
| 1 second | 48,000 | 96,000 |
| 3 seconds | 144,000 | 288,000 |
| 6 seconds | 288,000 | 576,000 |
| 8 seconds | 384,000 | 768,000 |

The native bridge accepts headerless PCM. A producer handling WAV, AAC, MP3, FLAC or other formats decodes and resamples the source before sending it. For example, a host with ffmpeg can produce a compatible test file.

```sh
ffmpeg -v error -i custom-audio.wav -f s16le -ac 1 -ar 48000 custom-audio.pcm
```

For a controlled tone, the producer can generate PCM samples directly.

```text
sample[n] = int16(amplitude × sin(2π × frequency × n / 48000))
```

Maintain the absolute sample index across consecutive blocks to preserve phase continuity. Keeping the amplitude below the signed 16-bit limit leaves headroom for downstream mixing.

The `uplink_play` executable and its decoding wrapper remain PAL-specific. The Realme XT implementation accepts decoded audio through the `vaani_audio_bridge` socket protocol described below.

## 5. Root initialization and backend selection

The shared native executable selects its backend at startup. The Realme XT route is selected by two exact Android system properties.

```c
char device[PROP_VALUE_MAX] = {0};
char platform[PROP_VALUE_MAX] = {0};
__system_property_get("ro.product.device", device);
__system_property_get("ro.board.platform", platform);

g_xt = strcmp(device, "RMX1921") == 0 &&
       strcmp(platform, "sdm710") == 0;
```

The executable requires either its real or effective UID to be zero. In the Realme XT branch, vendor-library search-path re-execution and PAL initialization are skipped. The native backend opens the system TinyALSA library directly.

```c
dlopen("/system/lib64/libtinyalsa.so", RTLD_NOW | RTLD_LOCAL);
```

`RTLD_NOW` resolves required relocations when the library is loaded. `RTLD_LOCAL` limits exported symbol visibility to the local load group.

The source resolves TinyALSA entry points with `dlsym()`.

| Symbol | Role in the injection path |
|---|---|
| `mixer_open` | Open ALSA card 0 controls. |
| `mixer_close` | Release the mixer handle. |
| `mixer_get_num_ctls` | Obtain the number of controls for active-session detection. |
| `mixer_get_ctl` | Obtain a mixer control by enumeration index. |
| `mixer_ctl_get_name` | Read that control's name. |
| `mixer_get_ctl_by_name` | Resolve the named in-call music mixer control. |
| `mixer_ctl_get_value` | Check active voice routes and save previous mixer values. |
| `mixer_ctl_set_value` | Enable the playback route and restore it at teardown. |
| `mixer_ctl_set_array` | Submit the optional microphone-only mute command. |
| `pcm_open` | Open the selected ALSA PCM endpoint. |
| `pcm_is_ready` | Verify PCM configuration and readiness. |
| `pcm_write` | Write PCM sample bytes into the playback endpoint. |
| `pcm_close` | Close the PCM handle. |

The shared native executable also resolves capture functions for its other modes. TX playback uses `pcm_write`. The calls through TinyALSA use the existing ALSA control and PCM device interfaces exposed by the kernel.

## 6. Exact TinyALSA configuration and ABI

### 6.1 The PCM hardware endpoint

```text
ALSA card          0
PCM device         27
Subdevice          0
Stream direction   playback
Device node        /dev/snd/pcmC0D27p
PCM ID             MultiMedia9 (*)
Device owner       system:audio (observed)
```

The suffix `p` identifies the playback direction. TinyALSA opens the corresponding device node when the native code calls `pcm_open(0, 27, 0, &config)`. The driver negotiates the hardware parameters with the configuration supplied by the caller.

### 6.2 `struct pcm_config`

The backend declares the firmware-compatible TinyALSA structure locally. Its total size is checked at compile time with `_Static_assert(sizeof(struct pcm_config) == 40, ...)`.

| Field | Byte offset | Size | TX value supplied |
|---|---:|---:|---:|
| `channels` | 0x00 | 4 | 1 |
| `rate` | 0x04 | 4 | 48,000 |
| `period_size` | 0x08 | 4 | 240 |
| `period_count` | 0x0c | 4 | 4 |
| `format` | 0x10 | 4 | 0 |
| `start_threshold` | 0x14 | 4 | 0 |
| `stop_threshold` | 0x18 | 4 | 0 |
| `silence_threshold` | 0x1c | 4 | 0 |
| `silence_size` | 0x20 | 4 | 0 |
| `avail_min` | 0x24 | 4 | 0 |
| **Total** | | **40** | |

`format=0` means `PCM_FORMAT_S16_LE` in the investigated TinyALSA ABI. The threshold fields are initialized to zero, leaving their effective handling to the library and driver.

```c
struct pcm_config config = {
    .channels = 1,
    .rate = 48000,
    .period_size = 240,
    .period_count = 4
};

void *pcm = pcm_open(0, 27, 0, &config);
```

The third argument, zero, selects PCM output. The backend checks both the returned handle and `pcm_is_ready(pcm)`.

`period_size` is measured in frames, while `pcm_write()` takes a byte count. One 240-frame period requires 480 bytes at mono S16_LE. Four periods provide a configured 960-frame, 1,920-byte hardware buffer, equivalent to 20 ms of source PCM.

The period count describes the configured buffer capacity. Actual queue occupancy varies with playback progress, and later DSP and modem buffering contribute additional latency.

### 6.3 Return-value convention

This TinyALSA interface returns zero on successful `pcm_write()`. The shared worker expects a byte count, so `xt_audio_transfer()` translates the result.

```c
return stream->transfer(stream->pcm, buffer, (unsigned int)size) == 0
    ? (ssize_t)size
    : -1;
```

A successful TinyALSA write is represented as the entire requested byte count. A nonzero result becomes a native transfer failure. There is no partial-write retry or ALSA recovery loop inside this wrapper.

## 7. Selecting the active voice session and enabling the uplink

### 7.1 SIM 1 detection

Before changing controls, `xt_audio_open(XT_TX)` opens mixer card 0 and calls `sim1_active()`.

The detector enumerates the ALSA mixer controls and checks the first value of controls whose names begin with these prefixes.

| Prefix | Interpretation |
|---|---|
| `VoiceMMode1_Tx Mixer ` | A value of 1 indicates an active SIM 1 transmit route. |
| `VoiceMMode2_Tx Mixer ` | A value of 1 causes the current backend to reject the session. |

At least one matching SIM 1 route must be active. An active secondary route takes precedence as a rejection, even if a SIM 1 route is also enabled. An idle cellular voice graph fails the same check.

The earlier handset call investigation observed `VoiceMMode1_Tx Mixer INT3_MI2S_TX_MMode1` and `INT0_MI2S_RX_Voice Mixer VoiceMMode1` enabled. Other call audio routes can expose different control suffixes, which is why the code checks the transmit prefix.

These checks select the current DSP graph using existing mixer state. The native process relies on a user-established cellular call for the voice session.

### 7.2 Mixer control

The exact injection route is

```text
Incall_Music Audio Mixer MultiMedia9
```

The researched firmware exposed this control as mixer index 1468, type BOOL, with two values. Control indices can change between builds. The native implementation resolves it by name.

The backend reads element index 0, requires its existing value to be zero, records the original state, then sets that element to one. Index 1 is left untouched.

```c
void *route = mixer_get_ctl_by_name(mixer,
    "Incall_Music Audio Mixer MultiMedia9");

if (!route || mixer_ctl_get_value(route, 0) != 0)
    /* refuse to acquire this route */;

mixer_ctl_set_value(route, 0, 1);
```

The actual source records successful changes through `set_control()`. This provides ownership of the route for the lifetime of the native stream and makes it possible to restore the previous value.

An already enabled route causes startup failure. Another process may be using the endpoint, or an earlier process may have terminated before restoring its controls.

### 7.3 Open sequence

The Realme XT startup path follows this sequence.

1. Allocate a zero-initialized native stream object.
2. Load the TinyALSA library and resolve the required symbols.
3. Open mixer card 0.
4. Verify the active SIM 1 transmit graph.
5. Resolve the in-call music control and verify that index 0 is unused.
6. Enable index 0 and save its prior value.
7. Open the MultiMedia9 PCM playback device using the fixed hardware configuration.
8. Verify that the PCM handle is ready.
9. Return the stream to the native bridge.

Failures run the same cleanup function as normal closure, including rollback of mixer changes already made.

In TX-only mode, the bridge acquires just the injection stream. Its ordinary duplex mode also acquires the companion capture stream before signalling readiness. Successful startup therefore depends on ownership of both endpoints in duplex mode.

The legacy HAL exposes a second in-call music mixer named `Incall_Music_2 Audio Mixer MultiMedia9` (historically index 1472). It remains outside the current supported backend.

## 8. Streaming PCM to the native injector

The bridge uses an abstract Unix domain stream socket. The producer creates the listening socket first. The bridge connects to it as a client through `connect_abstract_socket()`.

```text
address family  AF_UNIX
socket type     SOCK_STREAM
sun_path[0]     NUL
sun_path[1...]  socket name
```

Abstract socket names live in the Unix socket namespace and require no filesystem socket file. The producer and the root bridge must be able to communicate under the device's socket and SELinux policy.

A transmit-only session is started with

```sh
su -c '/data/adb/ksu/bin/vaani_audio_bridge --socket xt-uplink-test --mode tx'
```

The command assumes the producer is already listening on the abstract socket named `xt-uplink-test` and a SIM 1 cellular call is active.

The native executable connects to the socket before opening the ALSA route. After startup succeeds it sends a readiness frame, then starts the TX worker. This provides a useful boundary for producers to wait for before submitting audio.

### 8.1 Message framing

Each message begins with a five-byte header.

| Offset | Field |
|---|---|
| 0 | Message type, one unsigned byte. |
| 1–4 | Payload length, unsigned little-endian 32-bit integer. |
| 5 onward | Payload bytes. |

The protocol supports the following injection-related messages.

| Type | Name | Direction | Payload |
|---|---|---|---|
| 0x01 | `MSG_TX_PCM` | Producer → bridge | Raw 48 kHz mono S16_LE samples. |
| 0x03 | `MSG_FLUSH` | Producer → bridge | Empty payload. |
| 0x04 | `MSG_STOP` | Producer → bridge | Empty payload. |
| 0x05 | `MSG_ERROR` | Bridge → producer | Native error message as bytes. |
| 0x06 | `MSG_READY` | Bridge → producer | Empty payload, requested legacy backend streams opened. |
| 0x08 | `MSG_SET_LEGACY_MUTE` | Producer → bridge | One byte, 0 for unmute or 1 for mute. |
| 0x09 | `MSG_LEGACY_MUTE_STATE` | Bridge → producer | One byte, acknowledged mute value. |
| 0x0a | `MSG_READY_LEGACY_MUTE` | Bridge → producer | Empty payload, streams opened and initial mic-only mute applied. |

The shared protocol additionally reserves `0x02` for capture PCM in duplex and receive-only modes. It carries bytes in the opposite direction from TX.

A regular 20 ms TX block is 1,920 bytes, or `0x780`. The header is

```text
01 80 07 00 00
```

A flush header consists of

```text
03 00 00 00 00
```

A stop header consists of

```text
04 00 00 00 00
```

The message reader accumulates a complete header and then a complete payload. Socket reads may return fewer bytes than requested, and the native `read_all()` helper handles that case. The maximum accepted payload length is 128 KiB (131,072 bytes).

The wire format has fixed audio parameters, no sample timestamps, and no PCM alignment check. Producers must send complete two-byte samples, maintain correct byte order, and preserve sample boundaries across messages.

### 8.2 Ring buffering

The native producer thread and TX worker share an eight-second PCM ring.

```text
TX_RING_CAP = 48,000 × 2 × 8 = 768,000 bytes
```

The ring stores raw sample bytes. Its head, tail and count are protected by a pthread mutex.

`rb_push()` appends received PCM. When the new data would exceed ring capacity, it discards enough of the oldest queued data to make room. The worker consequently favors newer audio when the buffer is overloaded. The ring function can also retain only the newest capacity-sized suffix of an oversized input, although the socket's 128 KiB limit prevents a single normal frame from reaching that branch.

This is an asynchronous producer-consumer design. Sending a complete long recording as fast as the socket accepts it can fill the ring and cause abrupt skipped audio. A producer should pace playback approximately in real time or otherwise limit its queued data.

### 8.3 Worker block size and hardware writes

The native TX worker pops 1,920 bytes per iteration. This represents 20 ms of mono 48 kHz PCM. It then divides the block into four writes of 480 bytes each, matching the PCM period configured for Realme XT.

```text
20 ms worker block = 1,920 bytes
    bytes 0–479       → PCM write 1 (5 ms)
    bytes 480–959     → PCM write 2 (5 ms)
    bytes 960–1439    → PCM write 3 (5 ms)
    bytes 1440–1919   → PCM write 4 (5 ms)
```

The common worker loop constructs a buffer describing the remaining bytes and limits each Realme XT transfer to 480 bytes.

```c
size_t bytes = buf.size;
if (g_xt && bytes > 480) bytes = 480;

ssize_t w = xt_audio_transfer(xt, buf.buffer, bytes);
```

The wrapper passes those bytes directly to the TinyALSA `pcm_write` function. A successful write advances the worker's offset. The loop continues until the full block is transferred, a stop is requested, or a transfer fails.

The worker does not perform a fixed 20 ms sleep between blocks. Its playback rate is governed by the blocking PCM interface and availability of hardware buffer space.

### 8.4 Silence during pauses

If the ring contains less than 1,920 bytes, the worker copies what is available and zero-fills the remaining block. An empty ring produces four periods of digital silence.

Continuous writes keep the native playback stream open across bursts of custom audio. This supports conversational pauses without reopening the mixer route for each utterance.

Zero PCM in MultiMedia9 represents silence in the custom source. The physical microphone remains a separate contributor unless the microphone-only mute described below is active. Custom-source gain is controlled by the amplitude of the submitted PCM samples. The Realme XT TX path exposes no independent stream-volume command.

### 8.5 Feeding a finite custom recording

A standalone PCM producer can use the native protocol directly. The essential sequence is

```text
listen on abstract AF_UNIX socket "xt-uplink-test"
start root bridge with --socket xt-uplink-test --mode tx
accept bridge connection
read complete framed MSG_READY (0x06)

for each 1920-byte block in the decoded PCM file:
    ensure block contains complete 16-bit samples
    send byte 0x01
    send uint32_le(length of block)
    send block bytes
    pace transmission against a monotonic 20 ms schedule

allow the final samples to drain through the native queue and playback path
send MSG_STOP (0x04 with length 0)
close producer connection
```

The finite input may contain a shorter last block. Send its true even byte length. The bridge fills any unused portion of its final worker block with silence. A producer can also monitor `MSG_ERROR` on an independent read loop so hardware failures are detected while sending audio.

The timing schedule should be relative to the start of playback, rather than accumulating a new 20 ms sleep after each socket write. This limits drift due to scheduling and encoding overhead. The drain step requires an allowance for the remaining queued audio because native playback completion is currently unacknowledged.

### 8.6 Flushing queued audio

`MSG_FLUSH` invokes `rb_flush()`. The function clears ring head, tail and count under the mutex. A subsequent pop produces silence until new PCM arrives.

The worker's current 20 ms block, data already written to TinyALSA, and samples further downstream belong to separate buffers. They may remain audible briefly after a ring flush.

The current protocol supplies no playback position or drain acknowledgment. The native `ringFlush` diagnostic records the time of the ring reset.

## 9. Keeping injection audible while muting the physical microphone

The Realme XT voice graph requires a different mute point to preserve the injected audio when the microphone is silenced.

### 9.1 Ordinary call mute

The earlier live investigation established that Android's ordinary cellular microphone mute silenced both the physical microphone and the MultiMedia9 tone. The remote participant heard silence with mute enabled, and the same tone became audible immediately after unmuting.

Disassembly traced the normal HAL path through `voice_set_mic_mute` and `platform_set_mic_mute`, which operate on `Voice Tx Mute`. That control acts on the combined transmit path downstream of the in-call music mixer.

```mermaid
flowchart LR
    Mic[Physical mic] --> Mix[Combined voice TX]
    Music[MultiMedia9 injection] --> Mix
    Mix --> Mute[Voice Tx Mute]
    Mute --> Modem[Modem]
```

A separate experiment disabled `VoiceMMode1_Tx Mixer INT3_MI2S_TX_MMode1`. That also silenced the injected tone. The observed legacy graph depends on the microphone route remaining active for voice TX frame processing.

### 9.2 Mic-only device mute

The implemented workaround uses the Qualcomm control named

```text
Voice Tx Device Mute
```

This applies a device-level mute against the SIM 1 voice session while leaving the voice route and MultiMedia9 playback active.

```mermaid
flowchart LR
    Mic[Physical mic] --> DeviceMute[Voice Tx Device Mute]
    DeviceMute --> Mix[Combined voice TX]
    Music[MultiMedia9 injection] --> Mix
    Mix --> Modem[Modem]
```

The control accepts three values as one array operation. The native implementation resolves `mixer_ctl_set_array` and issues

```c
const long command[] = {muted, 0x11c05000, 0};

mixer_ctl_set_array(control, command,
                    sizeof(command) / sizeof(command[0]));
```

| Array element | Meaning |
|---|---|
| 0 | Requested mute state, 1 or 0. |
| 1 | SIM 1 voice session ID, `0x11c05000`. |
| 2 | Zero, the final command parameter used by the implementation. |

On the ARM64 TinyALSA interface, integer array elements are supplied as native `long` values. Consequently each element occupies eight bytes on the target ABI and the element count is three. The call passes a count of elements, with the data layout expected by the library.

The backend records the mute as applied only after TinyALSA returns success. The optional mute mode requires this control and the corresponding array API. Ordinary transmit-only injection requires the mixer and playback APIs described earlier.

### 9.3 Native control sequence

Start the native bridge with `--mode duplex-legacy-mute` to request mic-only mute at startup. This mode acquires the requested native streams, applies the microphone mute, and then sends `MSG_READY_LEGACY_MUTE` (`0x0a`).

A producer can subsequently toggle the control through the framed socket.

```text
08 01 00 00 00 01   mute physical microphone
08 01 00 00 00 00   unmute physical microphone

09 01 00 00 00 01   acknowledged muted state
09 01 00 00 00 00   acknowledged unmuted state
```

The bridge accepts these mute commands in legacy-mute mode. Invalid lengths or values are ignored by the command dispatcher. A failed mixer write sends an error and stops the bridge. A successful operation returns the acknowledged state.

The normal TX-only mode leaves the microphone state alone. In the current executable, `duplex-legacy-mute` is a duplex mode, so its startup also requires the second native stream to open successfully.

### 9.4 Restoration

The stream tracks whether it applied microphone mute. During teardown, `xt_audio_restore_routes()` sends a mute value of zero if that state is active, then restores the mixer controls recorded during route setup.

This restores the native mute applied by the bridge. The code tracks its own mute state and does not snapshot an independently configured pre-existing device mute.

The user confirmed the implemented workaround during live Realme XT testing. The physical microphone could be muted while the custom audio continued reaching the other telephone.

## 10. Building and checking the native executable

The Realme XT and PAL routes share the native bridge executable. Build both C translation units together with the Android NDK; the Realme XT implementation is contained in `realme_xt_audio.c`.

The current native build uses Android NDK 27.2.12479018, targets AArch64 Android API 31, and produces a position-independent executable.

An equivalent standalone host build, executed from the repository root, is

```sh
NDK="/home/kanhaji/Android/Sdk/ndk/27.2.12479018"
CLANG="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/clang"

"$CLANG" --target=aarch64-linux-android31 \
  -O2 -Wall -Wextra -fPIE -pie -Wl,-z,max-page-size=16384 -s \
  uplink-cli/vaani_audio_bridge.c uplink-cli/realme_xt_audio.c \
  -ldl -pthread -o /tmp/vaani_audio_bridge
```

This links the Android native executable and resolves TinyALSA at runtime from the phone's system image. A separate TinyALSA build or a compiler on the phone is unnecessary for this host-build route.

The native executable is installed under `/data/adb/ksu/bin/vaani_audio_bridge` on the investigated device, with executable permissions. The checked-in root installer verifies the incoming binary checksum, executes `--check` on a staged candidate, and then replaces the target file after validation.

The repository's standalone `uplink-cli/install.sh` also supports compiling the bridge on the device using Termux clang. That is an alternative development toolchain for the same two C sources.

Run the preflight check outside an active call.

```sh
adb shell 'su -c "/data/adb/ksu/bin/vaani_audio_bridge --check"'
```

For Realme XT, the check performs a read-only capability inspection:

- Loads `/system/lib64/libtinyalsa.so`.
- Opens ALSA mixer card 0.
- Finds the injection control and the companion native capture controls, including `Voc VSID`.
- Resolves the required mixer and PCM entry points.
- Checks write access to `/dev/snd/pcmC0D27p` and read access to `/dev/snd/pcmC0D0c`.
- Closes the mixer and unloads the library.

Exit status zero means those checks passed. The check neither opens the in-call PCM stream nor changes mixer values. Actual stream acquisition, active-session matching, optional mic-only mute support and remote delivery are established during a live session.

## 11. Ending injection and releasing resources

The bridge exits after receiving `MSG_STOP`, observing a socket disconnect, encountering a read/write failure, or receiving a supported stop signal.

`SIGINT` and `SIGTERM` set the global stop flag. `SIGPIPE` is ignored, allowing socket-write failures to use the normal error path. A worker error sends `MSG_ERROR`, sets the stop flag and shuts down the socket to wake the main reader.

The normal cleanup sequence is

1. Set the global stop flag.
2. Shut down and close the socket.
3. Wait up to approximately 500 ms for the TX and other active worker to finish.
4. Join workers that reported completion.
5. Close the Realme XT PCM handle.
6. Clear device microphone mute if the stream applied it.
7. Restore the previous mixer-control values in reverse change order.
8. Close the mixer handle and unload TinyALSA.
9. Release the remaining native allocations.

When a worker remains blocked beyond the 500 ms wait, the bridge takes a best-effort cleanup path that restores controls directly without closing the PCM handle through that worker's stream object. Process exit then releases remaining kernel file descriptors. A forced process kill or driver failure can leave a mixer control enabled, which warrants checking the control state before the next attempt.

Sending stop immediately after the last PCM frame can interrupt remaining queued audio. Allow playback time for the final samples to leave the ring before ending a finite injection. The protocol currently provides no end-of-playback acknowledgment.

The modem voice session has its own lifecycle. Native stream cleanup releases the extra in-call music path.

## 12. Verification and measurement

### 12.1 Read-only hardware inspection

The device properties and PCM endpoint can be inspected without opening a playback stream.

```sh
adb shell 'getprop ro.product.device; getprop ro.board.platform; getprop ro.build.version.release'
adb shell 'su -c "cat /proc/asound/card0/pcm27p/info"'
adb shell 'su -c "cat /proc/asound/card0/pcm27p/sub0/hw_params"'
adb shell 'su -c "cat /proc/asound/card0/pcm27p/sub0/status"'
```

On the investigated device, `info` reported card 0, device 27, stream PLAYBACK and ID `MultiMedia9 (*)`. When idle, the latter two files reported `closed`.

During the historical live playback test, kernel hardware parameters showed

```text
access: RW_INTERLEAVED
format: S16_LE
channels: 1
rate: 48000
period_size: 240
buffer_size: 960
```

The observed stream status was `RUNNING`, with `delay: 720`, `avail: 240` and a steadily advancing hardware pointer. These values are a historical runtime sample. Queue occupancy varies during normal playback.

### 12.2 Controlled remote verification

The original investigation used a user-initiated SIM 1 Jio VoLTE call and known test tones. A three-second 440 Hz tone and a six-second sequence alternating 660 Hz and 880 Hz were heard clearly on the remote device.

The expected input counts for those two tests are 288,000 bytes and 576,000 bytes respectively. The remote listening confirmation established end-to-end audio delivery for the researched route.

The subsequent microphone-mute test established that ordinary call mute suppressed the custom audio, and disabling the active physical microphone route caused a similar loss. The implemented device-mute workaround was later confirmed by the user during live usage.

| Observation | What it establishes |
|---|---|
| `--check` returns 0 | The required baseline library, symbols, mixer controls and node access are available. |
| Native readiness frame arrives | The requested stream handles and mixer routes opened successfully. |
| `first TX chunk written` appears | The first worker transfer attempt finished. Check for a write error as well, since this line is emitted even if the first attempt fails. |
| PCM status is `RUNNING` | The ALSA playback endpoint is running. |
| Hardware pointer advances | The kernel playback interface is processing samples. |
| `uplinkOnset` appears | A signal-bearing worker block completed submission after a quiet interval. |
| Remote device hears the test audio | The injected signal reached the far end of the carrier call. |

The native readiness frame precedes the creation of the worker threads. A later worker-start or write failure can still terminate the session.

### 12.3 Native timing logs

The bridge writes diagnostics to stderr and Android logcat under the tag `VaaniBridge`.

```sh
adb logcat -s VaaniBridge
```

Relevant messages include

```text
tx_worker: Realme XT MultiMedia9 started (48kHz)
tx_worker: first TX chunk written
main: first MSG_TX_PCM len=1920
uplinkOnset monotonicMs=<time> queueMs=<remaining>
ringFlush monotonicMs=<time>
Realme XT legacy microphone mute applied
Realme XT legacy microphone muted=1
tx_worker: stopped chunks=<count>
```

The worker scans each 20 ms block as signed 16-bit samples. A magnitude greater than 128 classifies the block as signal-bearing. After at least eight quiet blocks (160 ms), the next signal-bearing block generates an `uplinkOnset` event once the entire block has been written. The initial quiet counter is set to 20, which permits the first audible block to produce the event.

The timestamp is obtained from `CLOCK_MONOTONIC` before the four period writes. `queueMs` is the number of ring bytes remaining after that block was popped, divided by 96 bytes per millisecond.

This event measures local PCM submission timing. The time at which the remote participant hears the first sample also includes hardware, DSP, modem, carrier and far-end buffering. The log does not independently measure that remote arrival time.

## 13. Diagnosing injection problems

| Symptom | Relevant native boundary to inspect |
|---|---|
| Root check failure | Verify the executable runs with real or effective root UID and appropriate device access. |
| Wrong backend selected | Compare the actual device and platform properties with `RMX1921` and `sdm710`. |
| Capability check fails | Check TinyALSA ABI, required symbols, the named mixer controls, and playback/capture node permissions. |
| SIM 1 audio could not open | Check active `VoiceMMode1_Tx Mixer` controls, absence of an active secondary transmit route, existing route ownership and PCM availability. |
| PCM open failure | Check card 0/device 27 playback access, hardware parameter compatibility and competing consumers of the endpoint. |
| ALSA plays but remote side hears silence | Check that the call is active, in-call music route index 0 is enabled, ordinary combined voice mute is clear and the input has signal energy. |
| Muting the mic also silences custom audio | Inspect the combined `Voice Tx Mute` control and use the supported `Voice Tx Device Mute` command during legacy-mute mode. |
| Legacy mic-only mute fails | Check the named control, `mixer_ctl_set_array` availability, native-long ABI and SIM 1 VSID. |
| Error during socket connection | Check the listening abstract socket name, startup order and root-domain socket access. |
| Unexpected or distorted audio | Check 48 kHz rate, mono signed 16-bit little-endian encoding and two-byte sample alignment. |
| Audible pauses or gaps | Inspect producer starvation, scheduling and PCM transfer failures. The worker fills missing PCM with silence. |
| Audio skips forward | Inspect overflow of the eight-second ring, which evicts its oldest bytes. |
| Increasing playback delay | Examine native ring backlog and downstream buffer occupancy. |
| Audio tail after flush | Account for the worker's active block and already submitted PCM. |
| Repeated failure after abrupt termination | Inspect whether the in-call music control remained enabled or another process still owns the PCM endpoint. |
| Failure after a firmware update | Recheck PCM numbering, named mixer controls, active-route detection, root policy and TinyALSA structure layout. |

The bridge reports `Uplink write ended unexpectedly` when a TinyALSA transfer fails. The shared error path stops the native session and initiates cleanup. There is no automatic PCM reopen within the current transmission loop.

The Realme XT backend is additive to the PAL implementation. Its exact device/platform gate selects TinyALSA on the legacy target, while the existing PAL stream handling remains available for the Poco F5.

## 14. Native source reference

| Source | Relevant implementation |
|---|---|
| [realme_xt_audio.c](../uplink-cli/realme_xt_audio.c) | Exact TinyALSA ABI, SIM 1 active-session detection, mixer route acquisition, PCM open and transfer, device mute and restoration. |
| [realme_xt_audio.h](../uplink-cli/realme_xt_audio.h) | Native backend interface and stream modes. |
| [vaani_audio_bridge.c](../uplink-cli/vaani_audio_bridge.c) | Backend selection, native socket framing, ring buffering, playback worker, readiness, microphone mute commands and shutdown. |
| [install.sh](../uplink-cli/install.sh) | Standalone on-device compilation path for the native tools. |
| [Root binary installer](../Vaani/dialer/src/main/assets/cellular-bridge/install.sh) | Root platform preflight, checksum verification and checked native executable installation. |
| [NDK build definition](../Vaani/dialer/build.gradle.kts) | AArch64 Android native executable compiler arguments and sources. |
| [uplink-injection.md](uplink-injection.md) | Existing PAL-based injection mechanism for the Poco F5. |

The historical Realme XT hardware investigation is preserved in the local research file `/home/kanhaji/Projects/uplink-test/UPLINK_IMPLEMENTATION_SPEC.md`. Its hardware measurements and disassembly describe the examined firmware. The checked-in native C sources define the current implementation, including the SIM 1 restriction and the later microphone-only mute workaround.
