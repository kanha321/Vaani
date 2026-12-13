# 03 Native Tools

The two native programs (uplink_play and vaani_audio_bridge) and how they are installed.

## uplink_play: the file and tone injector

`uplink_play` is the standalone native injector. It feeds a file, stdin, or a generated tone into the call.

### Inputs
- **WAV:** parsed as RIFF/WAVE. Needs a `fmt ` chunk before `data`, format code 1, 16-bit PCM, one or two channels. Extensible WAV, float PCM, compressed WAV and other bit depths are rejected. Unknown chunks are skipped.
- **Raw PCM:** use `--raw`, and describe it with `-r` (rate, default 48000) and `-c` (channels, default 1). Raw files carry no metadata, so wrong flags mean wrong pitch or noise.
- **Compressed audio (mp3, m4a):** the wrapper `uplink_play.sh` decodes with ffmpeg to 48 kHz mono S16_LE and pipes it in. Default ffmpeg path is the Termux one. `FFMPEG_BIN` and `UPLINK_PLAY_BIN` override paths.
- **Tone:** `--tone <Hz>`. Mono sine wave at amplitude 16000. Default duration 3 seconds. Duration 0 means continuous. Phase continues across blocks.

### Options worth knowing
- Chunk duration: 10 to 200 ms, default 20 (`--chunk-ms`).
- Volume: `-v`, clamped 0.0 to 1.0.
- Looping: `-l N`; `--loop 0` repeats forever. Works on seekable files only. Looping stdin is rejected.
- Tone sample rates validate from 8,000 to 192,000 Hz, but 48 kHz mono is the proven route.

### Examples (during an active call)
```sh
adb shell 'su -c "/data/adb/ksu/bin/uplink_play /sdcard/Download/custom.wav"'
adb shell 'su -c "/data/adb/ksu/bin/uplink_play --tone 880 -d 3 -v 0.7"'
adb shell 'su -c "/data/adb/ksu/bin/uplink_play.sh /sdcard/Download/custom.mp3"'
```

### Caveats
- The tone branch does one write per block and does not retry partial writes. The file loop does.
- The wrapper builds commands with `eval` and interpolated strings, so unusual file names may break quoting.
- Run the wrapper as root when ffmpeg lives in Termux's private directory.

## vaani_audio_bridge: the live socket helper

This is the helper used for live conversation. It runs in TX-only mode.

```sh
su -c '/data/adb/ksu/bin/vaani_audio_bridge --socket <abstract-socket-name> --mode tx'
```

### Connection
A producer must already be listening on a Unix abstract socket. The helper is the client: it makes an `AF_UNIX` stream socket, puts a zero byte first in the name, and connects.

### Data flow
Producer, then socket, then frame parser, then a mutex-protected ring, then a 20 ms TX worker, then `pal_stream_write`, then the uplink.

### Message framing
Five-byte header: one type byte, then a 32-bit little-endian payload length. Maximum payload is 131,072 bytes.

| Type | Name | Effect |
|---|---|---|
| `0x01` | `MSG_TX_PCM` | Append 48 kHz mono S16_LE samples to the ring |
| `0x03` | `MSG_FLUSH` | Clear queued ring contents |
| `0x04` | `MSG_STOP` | Stop the helper |
| `0x05` | `MSG_ERROR` | Helper reports a native failure to the producer |

A 20 ms block is 1,920 bytes (`0x780`), so its header is `01 80 07 00 00`. A flush header is `03 00 00 00 00`. There is no rate negotiation, timestamp or alignment check. Send whole two-byte samples.

### The ring
Capacity is 768,000 bytes, which is eight seconds. When it overflows, the oldest bytes are dropped. That favors fresh audio but can cause an audible jump. Keep the producer near real-time speed.

### The TX worker
Every cycle it pops 1,920 bytes. Anything missing is filled with zeros, so an empty ring sends 20 ms of silence. This keeps the stream open during pauses. A long input stall means silence on the call.

### Flush
`MSG_FLUSH` resets the ring. It cannot recall the block the worker already holds, samples already given to PAL, or carrier buffering. So a short tail can still play. There is no flush acknowledgment.

### Stopping
It stops on `MSG_STOP` or socket failure. On a worker error it sends `MSG_ERROR` and shuts the socket. It waits about 500 ms for the worker; a blocked vendor call can take longer.

## Compiling and installing the native tools

The installer builds on the phone with Termux clang, as root.

### What install.sh does
1. Stages the C sources in `/data/local/tmp`.
2. Compiles them as root.
3. Writes the executables to `/data/adb/ksu/bin`.
4. Sets executable permissions.
5. Removes the staging files.
It also installs `uplink_play.sh`.

### Compile commands
```sh
/data/data/com.termux/files/usr/bin/clang -O2 -Wall -Wextra /data/local/tmp/.uplink_play_build.c -ldl -lm -o /data/adb/ksu/bin/uplink_play
/data/data/com.termux/files/usr/bin/clang -O2 -Wall -Wextra /data/local/tmp/.vaani_bridge_build.c -ldl -lpthread -o /data/adb/ksu/bin/vaani_audio_bridge
```
`uplink_play` links `libdl` and `libm`. The bridge links `libdl` and pthreads.

### Cautions
- Install while no playback process is running, because the executables are overwritten directly.
- The structure layout and PAL symbols must match the target phone's vendor library.
