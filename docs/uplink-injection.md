# Sending custom audio into a cellular uplink

This document explains how the native tools in `uplink-cli/` inject custom audio into an existing cellular/IMS voice call. It follows the native sources inspected on 13 December 2026.

The working mechanism is to execute a native process as root, load `/vendor/lib64/libpalclient.so`, open `PAL_STREAM_VOICE_CALL_MUSIC` with stream type `7` and output direction `1`, and write signed 16-bit PCM into that stream. Qualcomm's vendor audio stack attaches this stream to the call's transmit graph. The remote participant then receives the supplied audio through the existing carrier voice connection.

Two native programs use this route. `uplink_play` accepts a WAV file, raw PCM, stdin, or a generated tone. `vaani_audio_bridge` accepts live PCM over a Unix socket and feeds a ring-buffered TX worker. Their PAL injection configuration is the same at 48 kHz mono. Their input and buffering mechanisms differ.

## 1. What travels through the uplink

Uplink means audio transmitted from the local phone toward the remote participant. The custom source can be a recording, synthesized speech, music, or generated samples. Its content becomes ordinary PCM before reaching PAL.

```mermaid
flowchart TD
    Source[Custom audio file or generated samples] --> Decode[Decode or generate PCM]
    Decode --> Native[Root native injector]
    Native --> Client[libpalclient.so]
    Client --> Service[Vendor PAL service]
    Service --> Stream[StreamInCall / VOICE_CALL_MUSIC]
    Stream --> AGM[AGM and DSP in-call music graph]
    AGM --> TX[Existing voice-call transmit graph]
    TX --> Modem[Modem and carrier voice connection]
    Modem --> Remote[Remote participant hears custom audio]
```

The native process provides sample bytes and stream attributes. PAL and the downstream voice graph perform the vendor-side routing. The existing cellular session supplies the voice transport and carrier codec.

The configured PCM sample rate describes the native stream input. The carrier's negotiated voice codec and its bandwidth are downstream properties. Feeding PAL 48 kHz PCM therefore does not establish a 48 kHz end-to-end carrier channel.

## 2. Hardware and privilege assumptions

The recorded working platform is a Poco F5, model `23049PCD8I`, with `marblein` device identity, Qualcomm `taro` platform, and `ukee` vendor configuration. The earlier investigation used Android 17 and KernelSU root with enforcing SELinux.

The native files rely on these conditions.

| Requirement | Reason |
|---|---|
| Active cellular/IMS voice call | Provides the live voice graph receiving injected audio. |
| Root execution through `su` | Gives the process access to the vendor PAL service under the investigated policy. |
| Compatible `/vendor/lib64/libpalclient.so` | Supplies the PAL client API. |
| Matching 64-bit ABI | Required by the locally declared packed structs and function pointers. |
| Vendor-library linker access | Allows the native executable to load the PAL client and its dependencies. |
| Valid file descriptor in `pal_buffer.alloc_handle` | Satisfies the PAL client's IPC marshalling behavior. |
| PCM with matching rate, bit depth, and channels | Allows PAL to interpret the sample bytes correctly. |

Both programs reject execution when both `getuid()` and `geteuid()` are nonzero. Root UID and SELinux service access are separate conditions. The investigated KernelSU domain could locate the PAL service. Compatibility on another root implementation or firmware requires checking its policy and libraries.

Earlier measurements found the injected tone in the cellular voice path. A VoIP communication-capture experiment did not receive that tone. The route described here targets cellular/IMS calls.

Hardware identifiers, disassembly results, graph IDs, and historical measurements are recorded in [project_context_handoff.md](project_context_handoff.md). Treat those as evidence from that device image. The source code defines the current native implementation.

## 3. Why direct PAL access was necessary here

The earlier investigation found a gap between Android's framework telephony output route and the vendor HAL's interpretation of it.

Audio policy exposed a `Telephony Tx` device and an `incall_music_uplink` output. A framework audio track reached the output with `AUDIO_OUTPUT_FLAG_INCALL_MUSIC`, and AudioFlinger reported sample writes.

At the vendor boundary, `/vendor/lib64/hw/audio.primary.taro.so` mapped that case to generic low-latency playback. Tracing recorded `PAL_STREAM_GENERIC`, type `8`, together with `PAL_DEVICE_NONE`, followed by `pal_stream_open` failure `-22`.

Calling the PAL client directly supplies the specific in-call music type `7`. The vendor's `StreamInCall` implementation then builds the in-call path.

The investigated vendor stack was traced as follows.

```text
root executable
    /vendor/lib64/libpalclient.so
    PAL IPC wrapper / pal-impl.so
    vendor.qti.hardware.pal@1.0::IPAL/default
    libar-pal.so
    StreamInCall / SessionAlsaPcm
    libagm_pcm_plugin.so / AGM
    DSP voice graph
    modem voice transport
```

The historical trace associated this injection with `PCM114`, `Incall_Music`, graph key `0xA1000000=0xA1000013`, and subgraph ID `0xB00000D6`. The existing call uplink was associated with `Voice_Call_Tx`, key value `0xB1000007`.

The native source selects the PAL stream type and supplies PCM. These graph names and IDs explain what the vendor investigation observed beneath that API. They are firmware-specific details.

## 4. Preparing the custom audio

### 4.1 Preferred common format

The live socket injector uses a fixed format.

```text
Sample rate        48,000 samples per second
Channels           1
Encoding           signed 16-bit PCM
Byte order         little-endian
Bytes per sample   2
Bytes per second   96,000
```

A sample ranges from `-32768` through `32767`. For example, sample `1000` is hexadecimal `0x03E8` and appears in the stream as bytes `E8 03`. Two adjacent bytes form one mono sample.

The relationship between duration and byte count is

```text
bytes = seconds × sample_rate × channel_count × bytes_per_sample
```

| Duration at 48 kHz mono S16_LE | Sample count | Byte count |
|---|---|---|
| 10 ms | 480 | 960 |
| 20 ms | 960 | 1,920 |
| 40 ms | 1,920 | 3,840 |
| 1 second | 48,000 | 96,000 |
| 3 seconds | 144,000 | 288,000 |
| 5 seconds | 240,000 | 480,000 |

Stereo interleaves left and right signed 16-bit samples. Its frame size is four bytes. The file injector supports mono or stereo, while the socket helper's TX configuration is fixed to mono.

### 4.2 WAV input

`uplink_play` parses a RIFF/WAVE stream before opening the PAL playback stream with the file's rate and channel count.

The parser verifies `RIFF` and `WAVE`, scans chunks until `data`, requires a preceding `fmt ` chunk, and accepts format code `1` with 16-bit PCM and one or two channels. It consumes chunk padding and skips unknown chunks. For non-seekable input, unknown chunks are skipped by reading bytes if seeking fails.

The WAV `data` payload supplies the audio samples. RIFF headers and metadata are consumed by the parser and kept out of the PAL write buffer. `WAVE_FORMAT_EXTENSIBLE`, compressed WAV, float PCM, and other bit depths fail the parser's current format checks.

### 4.3 Raw PCM input

`--raw` bypasses WAV parsing. `-r` and `-c` describe the supplied samples. Defaults are 48,000 Hz and one channel.

The raw format carries no embedded metadata. A mismatch between the stated rate and the actual sample rate changes duration and pitch. A mismatch in channel count changes how PAL groups successive sample values.

For a headerless file, use `--raw` explicitly. Although `uplink_play.sh` passes `.pcm` files directly to the executable, it does not infer `--raw` solely from the extension.

### 4.4 Compressed audio

The wrapper uses ffmpeg to decode compressed inputs into the common PCM format.

```sh
ffmpeg -v error -i custom-audio.mp3 -f s16le -ac 1 -ar 48000 -
```

The output is a byte stream on stdout. The corresponding injector consumes it through stdin.

```sh
uplink_play --raw -r 48000 -c 1 -
```

Decoding and resampling happen before these bytes reach `pal_stream_write()`. The PAL input in this path receives PCM.

The wrapper's default ffmpeg executable is `/data/data/com.termux/files/usr/bin/ffmpeg`. `FFMPEG_BIN` and `UPLINK_PLAY_BIN` can override the executable paths. Run the wrapper through root when its decoder lives inside Termux's private executable directory.

### 4.5 Generated samples

The tone mode creates a mono sine wave directly.

```text
sample[n] = int16(sin(2π × frequency × n / sample_rate) × 16000)
```

The absolute sample index continues across blocks, preserving waveform phase. The default duration is three seconds. A duration of zero selects continuous generation until stopped. The final tone block passes its actual sample-byte length to PAL.

Sources are [uplink_play.c](../uplink-cli/uplink_play.c) and [uplink_play.sh](../uplink-cli/uplink_play.sh).

## 5. Root initialization and dynamic linking

After validating command-line arguments and root UID, each native executable prepares the vendor library search path.

The program checks `LD_LIBRARY_PATH`. When `/vendor/lib64` is absent and `UPLINK_REEXEC` is unset, it prepends that directory, sets `UPLINK_REEXEC=1`, and re-executes `/proc/self/exe` with the same arguments.

This makes the updated environment available at process startup. The historical linker investigation found that this step allowed an executable installed in `/data/adb/ksu/bin` to load the vendor PAL library and its dependencies. The marker prevents repeated self-execution.

The file injector then opens `/dev/null` read-only and calls

```c
void *lib = dlopen("/vendor/lib64/libpalclient.so", RTLD_NOW);
```

It resolves these entry points through `dlsym()`.

| Symbol | Role |
|---|---|
| `pal_init` | Initialize PAL client state. |
| `pal_stream_open` | Open the in-call music stream. |
| `pal_stream_set_volume` | Request stream gain when available. |
| `pal_stream_start` | Start the stream. |
| `pal_stream_write` | Submit custom PCM samples. |
| `pal_stream_stop` | Stop the stream. |
| `pal_stream_close` | Release its handle. |
| `pal_deinit` | Deinitialize when available. |

The file injector requires init, open, start, write, stop, and close symbols. Volume and deinit are optional. The streaming helper also resolves read-related symbols because the same executable implements additional native modes.

The code installs `SIGINT` and `SIGTERM` handlers that set a stop flag. The streaming helper also ignores `SIGPIPE` so socket failure is handled through the transport code.

## 6. Exact PAL structures and calling convention

The helper declares a small portion of the vendor ABI locally. It uses `#pragma pack(push, 1)` and explicit padding. Correct field placement is essential because the dynamically loaded library receives pointers to these structures.

The following sizes and offsets assume the intended 64-bit ABI with eight-byte pointers and `size_t`.

### 6.1 `pal_channel_info`

| Field | Offset | Size |
|---|---|---|
| `channels` | `0x00` | 2 bytes |
| `ch_map` | `0x02` | 64 bytes |
| Total | | 66 bytes |

`fill_cfg()` sets `channels=1` and `ch_map[0]=1`, selecting the first channel mapping for mono data.

### 6.2 `pal_media_config`

| Field | Offset | Size |
|---|---|---|
| `sample_rate` | `0x00` | 4 bytes |
| `bit_width` | `0x04` | 4 bytes |
| `aud_fmt_id` | `0x08` | 4 bytes |
| `ch_info` | `0x0C` | 66 bytes |
| `pad` | `0x4E` | 2 bytes |
| Total | | `0x50`, 80 bytes |

`fill_cfg()` clears the structure, assigns the requested sample rate, sets `bit_width=16`, and uses `PAL_AUDIO_FMT_PCM_S16_LE=1`.

### 6.3 `pal_stream_attributes`

| Field | Offset | Size |
|---|---|---|
| `type` | `0x00` | 4 bytes |
| `info` | `0x04` | `0x2C`, 44 bytes |
| `flags` | `0x30` | 4 bytes |
| `direction` | `0x34` | 4 bytes |
| `in_media_config` | `0x38` | 80 bytes |
| `out_media_config` | `0x88` | 80 bytes |
| Total | | `0xD8`, 216 bytes |

For custom-audio playback, the entire `info` array remains zero. The existing cellular voice session supplies the call context. The injector does not create a new voice session or set a VSID in this array.

### 6.4 `pal_buffer`

| Field | Offset | Size |
|---|---|---|
| `buffer` | `0x00` | 8 bytes |
| `size` | `0x08` | 8 bytes |
| `offset` | `0x10` | 8 bytes |
| `ts` | `0x18` | 8 bytes |
| `flags` | `0x20` | 4 bytes |
| `pad` | `0x24` | 4 bytes |
| `metadata_size` | `0x28` | 8 bytes |
| `metadata` | `0x30` | 8 bytes |
| `alloc_handle` | `0x38` | 4 bytes |
| `alloc_size` | `0x3C` | 4 bytes |
| `alloc_offset` | `0x40` | 4 bytes |
| `pad2` | `0x44` | 4 bytes |
| Total | | `0x48`, 72 bytes |

Each write buffer is zero-initialized. The helper fills `buffer`, `size`, and `alloc_handle`.

`alloc_handle` receives the open `/dev/null` descriptor. The historical IPC tracing found that the PAL client attempted to duplicate this descriptor during marshalling. An invalid descriptor failed that path. The actual samples are supplied through the `buffer` pointer. `/dev/null` provides the valid handle required by that marshaller.

### 6.5 PAL function calls

The stream-open call used for injection is structurally the same.

```c
uint64_t *st = NULL;
int rc = p_open(&attr, 0, NULL, 0, NULL, NULL, 0, &st);
```

The two device/modifier counts are zero, the corresponding pointers are null, the callback is null, and the cookie is zero. The vendor returns the stream handle through `st`.

Successful streams proceed through `pal_stream_start`, repeated `pal_stream_write`, `pal_stream_stop`, and `pal_stream_close`.

## 7. Opening the in-call music stream

The injector zeroes the attributes and fills the exact playback configuration.

```c
struct pal_stream_attributes attr;
memset(&attr, 0, sizeof(attr));
attr.type = 7;       /* PAL_STREAM_VOICE_CALL_MUSIC */
attr.direction = 1;  /* PAL_AUDIO_OUTPUT */
```

Both media configurations receive the same PCM description. For the common path that is 48 kHz, 16-bit, format `1`, mono. The channel map starts with `1`, the first-channel mapping. Stereo file input sets the second channel map entry to `2`.

`pal_stream_open()` receives zero explicit devices and zero modifiers. The special in-call stream implementation attaches to the existing call context.

```c
uint64_t *stream = NULL;
int rc = p_open(&attr, 0, NULL, 0, NULL, NULL, 0, &stream);
```

The injector verifies a zero result and a non-null handle. A failed open exits the playback path after cleanup.

If `pal_stream_set_volume` is available, it supplies `pal_volume_data` with one channel pair for mono or two for stereo. Each pair has a channel mask and floating-point gain. The CLI clamps its requested volume to the range `0.0`–`1.0`. The streaming TX worker requests `1.0`. Both programs currently leave the volume-call result unchecked.

After volume setup, `pal_stream_start()` starts the stream. A successful start establishes the native playback stream, while remote hearing still depends on the downstream active call and supplied samples.

The output direction value matters on this firmware. The historical research recorded an audio-service crash after using the input direction with this stream type. The working playback code uses direction `1`.

## 8. Writing a custom file into the uplink

For file or stdin input, `uplink_play` computes a block size from its configured rate, channels, and chunk duration.

```text
chunk_frames = sample_rate × chunk_ms / 1000
frame_bytes  = channels × 2
chunk_bytes  = chunk_frames × frame_bytes
```

At the default 48 kHz mono and 20 ms, the block contains 960 samples and 1,920 bytes.

`read_exact()` collects bytes from the input until it fills the requested block, reaches EOF, encounters an error, or observes the stop flag. For WAV input, the loop tracks the declared data-chunk length. A final short block is allowed. The byte count is rounded down to a complete PCM frame before writing.

Each block is passed to PAL with a complete-write loop.

```c
size_t offset = 0;
while (offset < got && !g_stop) {
    struct pal_buffer buf;
    memset(&buf, 0, sizeof(buf));
    buf.buffer = pcm + offset;
    buf.size = got - offset;
    buf.alloc_handle = devnull;

    ssize_t written = p_write(stream, &buf);
    if (written <= 0) {
        /* Record failure and leave the write loop. */
        break;
    }
    offset += (size_t)written;
}
```

A positive partial write advances the buffer pointer and retries the unwritten suffix. A zero or negative result ends playback with an error. This handling keeps a temporary partial write from skipping samples in the file-input path.

The tone-generation branch currently performs one PAL write per generated block and checks whether the return value is positive. It does not retry a positive partial write in the same manner as the file loop. The streaming TX worker does implement a remainder loop.

There is no explicit sleep in the file playback loop. The observed working firmware paced the PAL writes at approximately 20 ms per 1,920-byte block. Playback timing therefore depends on PAL and the underlying device queue. Changing the chunk size changes submission granularity, while PAL controls actual consumption.

For looping, the injector seeks back to byte zero for raw files or the WAV data offset for WAV files. `--loop 0` repeats indefinitely on seekable file input. Looping stdin is explicitly rejected.

## 9. Streaming custom PCM through the socket helper

The live native helper supports a TX-only operating mode.

```sh
su -c '/data/adb/ksu/bin/vaani_audio_bridge --socket <abstract-socket-name> --mode tx'
```

A producer must already be listening on the named Unix abstract socket. The helper acts as a client. It creates an `AF_UNIX`, `SOCK_STREAM` socket, places a zero byte at the start of `sun_path`, copies the name after that zero, and connects using the length of the populated address.

The main thread receives framed messages and fills a ring. The TX worker independently removes samples and feeds PAL.

```mermaid
flowchart LR
    Producer[PCM producer] --> Socket[Unix stream socket]
    Socket --> Parser[Native frame parser]
    Parser --> Ring[Mutex-protected TX ring]
    Ring --> Worker[20 ms TX worker]
    Worker --> PAL[pal_stream_write]
    PAL --> Uplink[Cellular uplink]
```

### 9.1 TX message framing

Every message has a five-byte header.

| Byte offset | Value |
|---|---|
| `0` | Message type. |
| `1` | Payload length bits 0–7. |
| `2` | Payload length bits 8–15. |
| `3` | Payload length bits 16–23. |
| `4` | Payload length bits 24–31. |
| `5` onward | Payload. |

The length is a little-endian 32-bit value and counts payload bytes only.

| Message | Type | Effect on custom-audio playback |
|---|---|---|
| `MSG_TX_PCM` | `0x01` | Append 48 kHz mono S16_LE samples to the ring. |
| `MSG_FLUSH` | `0x03` | Clear queued ring contents. |
| `MSG_STOP` | `0x04` | Stop the helper. |
| `MSG_ERROR` | `0x05` | Helper reports a native failure to the producer. |

The parser permits a maximum payload of 131,072 bytes. It reads the complete header, checks the length, and then reads the complete payload before dispatching the message.

A 20 ms custom-audio block has 1,920 payload bytes, hexadecimal `0x780`. Its header is

```text
01 80 07 00 00
```

A flush has an empty payload and header

```text
03 00 00 00 00
```

The protocol assumes the PCM format from the source constants. It provides no sample-rate negotiation, embedded timestamps, or sample-alignment validation. Producers need to supply complete two-byte mono samples.

### 9.2 Ring capacity and overflow

The ring capacity is `48,000 × 2 × 8 = 768,000` bytes, representing eight seconds of custom audio.

`rb_push()` holds `g_rb_mu` while copying bytes and updating head, tail, and count. A write that overflows capacity discards the oldest queued bytes. An input buffer at least as large as the ring retains only its newest capacity-sized suffix. That latter branch exists in the ring function, although the socket's 128 KiB message cap prevents an ordinary single message from reaching it.

Oldest-byte eviction favors recent input under overload. It can cause an audible jump. Keeping producer throughput close to real-time consumption avoids accumulating seconds of stale audio or triggering this overflow policy.

### 9.3 Silence fill and complete PAL writes

The TX worker pops 1,920 bytes per cycle. It copies available custom samples and fills any remaining space with zeros. An empty ring yields 20 ms of digital silence.

The worker then loops over `pal_stream_write()` until the full block has been accepted or a failure occurs. This continues between custom-audio bursts, preserving an open in-call music stream during pauses.

The zero fill happens after the ring is read. Newly arriving samples become available for the following pop. Long input stalls therefore produce silence on the uplink until custom PCM resumes.

### 9.4 Flushing pending audio

`MSG_FLUSH` resets ring head, tail, and count under the ring mutex. The following TX pop produces silence unless new audio arrived after the flush.

A block already copied into the TX worker's local buffer is outside this reset. Samples already submitted to PAL or the downstream voice pipeline are also outside the ring. Flush therefore cancels ring-buffered audio, with the remaining audible tail depending on in-flight blocks and vendor/carrier buffering.

The protocol provides no flush acknowledgment or completed-playback position. The native diagnostic log records when the ring reset occurred.

Source is [vaani_audio_bridge.c](../uplink-cli/vaani_audio_bridge.c).

## 10. Running the custom-audio injector

The commands in this section feed an already active, user-initiated cellular call. The remote participant can hear the chosen audio through that call.

Play a PCM WAV file.

```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play /sdcard/Download/custom.wav"'
```

Play a headerless 48 kHz mono PCM file.

```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play --raw -r 48000 -c 1 /sdcard/Download/custom.pcm"'
```

Decode a compressed file and stream its samples through the wrapper.

```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play.sh /sdcard/Download/custom.mp3"'
```

Supply an explicit decoding pipeline.

```sh
adb shell 'su -c "/data/data/com.termux/files/usr/bin/ffmpeg -v error -i /sdcard/Download/custom.m4a -f s16le -ac 1 -ar 48000 - | /data/adb/ksu/bin/uplink_play --raw -r 48000 -c 1 -"'
```

Send a three-second tone at a requested stream gain of 0.7.

```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play --tone 880 -d 3 -v 0.7"'
```

Loop a WAV file three times with 20 ms blocks.

```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play -l 3 --chunk-ms 20 -v 0.5 /sdcard/Download/custom.wav"'
```

The native CLI accepts chunk durations from 10 through 200 ms, defaulting to 20. It accepts raw mono or stereo, and tone sample rates from 8,000 through 192,000 Hz at argument validation. Actual PAL support remains a vendor capability. The established common route is 48 kHz mono.

The wrapper builds shell commands with `eval` and interpolated argument strings. Its quoting behavior should be considered when supplying arbitrary filenames. The commands above use simple controlled paths.

## 11. Ending injection and releasing resources

At EOF, requested tone duration, signal, or write failure, `uplink_play` calls `pal_stream_stop()` and `pal_stream_close()`, then optional `pal_deinit()`. It frees the PCM buffer, unloads the library, closes `/dev/null`, and closes file input when appropriate.

`SIGINT` and `SIGTERM` set a stop flag. Input and PAL operations can block, so actual response time also depends on those calls returning or being interrupted. The standalone injector's read loop retries interrupted input while honoring the stop flag.

The socket helper accepts `MSG_STOP` or exits after socket failure. Worker errors send `MSG_ERROR`, set `g_stop`, and shut down the socket to wake the main reader. The helper waits up to approximately 500 ms for worker completion before its final cleanup. A blocked vendor call can exceed that wait.

Stopping custom-audio injection closes its in-call music stream. The existing cellular session has its own lifecycle.

## 12. Compiling and installing the native tools

The installer uses Termux clang on the device. It stages the C sources in `/data/local/tmp`, compiles as root, writes executables under `/data/adb/ksu/bin`, sets executable permissions, and removes its staging files.

The standalone injector links against `libdl` and `libm`.

```sh
/data/data/com.termux/files/usr/bin/clang \
  -O2 -Wall -Wextra /data/local/tmp/.uplink_play_build.c \
  -ldl -lm -o /data/adb/ksu/bin/uplink_play
```

The socket helper links against `libdl` and pthreads.

```sh
/data/data/com.termux/files/usr/bin/clang \
  -O2 -Wall -Wextra /data/local/tmp/.vaani_bridge_build.c \
  -ldl -lpthread -o /data/adb/ksu/bin/vaani_audio_bridge
```

The checked-in entry point is `uplink-cli/install.sh`. It also installs `uplink_play.sh`. The executable paths in these commands match the current installer and source defaults.

Installation writes the native executable files directly. Perform installation while their playback processes are idle. The native structure ABI and PAL symbol availability must match the target vendor library.

Source is [install.sh](../uplink-cli/install.sh).

## 13. How successful injection was established

The earlier investigation used controlled generated tones so signal energy and a known frequency could be checked independently of speech content.

A framework-only simulated call state produced digital-zero call capture when there was no active modem voice session. A separate ADSP voice-loopback experiment produced a strong injected tone in uplink capture, while control conditions stayed near silence.

The final recorded check used a user-initiated live carrier call. The injector sent an 880 Hz tone through `VOICE_CALL_MUSIC`. A three-second run wrote 288,000 bytes and a five-second run wrote 480,000 bytes. The remote participant's reception was confirmed by the user.

These byte counts agree with 48 kHz mono 16-bit PCM. The far-end confirmation establishes delivery through the carrier voice session on the investigated device.

The following observations establish different stages of progress.

| Observation | What it establishes |
|---|---|
| Library loads and symbols resolve | The process can access the expected client ABI. |
| `pal_stream_open()` succeeds | PAL accepted the requested stream attributes and returned a handle. |
| `pal_stream_start()` succeeds | The vendor stream entered its started state. |
| Positive `pal_stream_write()` result | PAL accepted some supplied bytes. |
| Expected total written byte count | The injector submitted the corresponding PCM duration. |
| Remote participant hears the chosen audio | The custom samples reached the far end of that call. |

The socket TX helper additionally emits `uplinkOnset` after a signal-bearing block follows at least eight quiet 20 ms blocks. It treats a sample magnitude above `128` as signal. The timestamp is taken before the PAL write sequence, and the line is logged after the block was fully written. `queueMs` is the ring bytes remaining after the pop divided by `96`.

That event approximates local submission onset. Carrier and remote-device buffering remain later stages. `ringFlush` records the native ring-reset time, with the same downstream cancellation limit described earlier.

Detailed historical controls and measurements are preserved in [project_context_handoff.md](project_context_handoff.md).

## 14. Diagnosing failed or distorted custom audio

| Symptom | Checks at the injection boundary |
|---|---|
| Root check fails | Execute the native tool through the intended root environment. |
| `dlopen()` fails | Inspect vendor library presence, linker search path at process startup, and dependency visibility. |
| PAL symbols fail to resolve | Compare the target library with the declared function names and ABI. |
| `pal_init()` fails | Inspect root-domain access to the vendor PAL service. |
| Stream open returns an error | Verify an active cellular session, type `7`, direction `1`, format, and firmware compatibility. |
| Stream starts but far end hears silence | Check supplied sample energy, volume request, actual call state, and vendor graph attachment. |
| Pitch or duration is wrong | Compare raw input sample rate with the declared `-r` rate. |
| Audio sounds like noise | Check bit depth, endianness, frame alignment, channel count, and whether compressed/container bytes reached the PCM path. |
| Repeated gaps | Inspect input starvation, decoder throughput, and ring underrun. |
| Playback jumps forward | Inspect native ring overflow, which evicts oldest queued bytes. |
| Playback has growing delay | Inspect accumulated socket and ring backlog plus PAL consumption. |
| Audio continues briefly after flush | Account for the worker's current block and samples already accepted downstream. |
| Failure after a ROM update | Recheck PAL ABI, linker policy, SELinux access, stream mappings, and supported formats. |

The streaming worker reports an uplink write failure if PAL returns zero or a negative value. The standalone file injector records write failure and exits with status `1`. Its completion log converts the total accepted bytes to seconds using the configured frame size and rate.

The volume API result is currently unchecked in both native injectors. Successful stream startup therefore establishes a playable stream, while actual gain should be confirmed by listening or a controlled measurement.

## 15. Native source reference

| File | Relevant implementation |
|---|---|
| [uplink_play.c](../uplink-cli/uplink_play.c) | Root checks, vendor linker setup, WAV/raw/tone inputs, PAL stream open/start/write/stop, volume, and file looping. |
| [uplink_play.sh](../uplink-cli/uplink_play.sh) | Compressed-audio decoding into 48 kHz mono S16_LE and piping into the file injector. |
| [vaani_audio_bridge.c](../uplink-cli/vaani_audio_bridge.c) | Socket-fed custom PCM, TX ring, continuous silence fill, flush control, and PAL TX worker. |
| [install.sh](../uplink-cli/install.sh) | On-device compilation and native tool installation. |
| [project_context_handoff.md](project_context_handoff.md) | Earlier device-specific reverse engineering and end-to-end measurements. |
