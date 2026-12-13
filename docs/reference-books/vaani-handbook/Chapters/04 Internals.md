# 04 Internals

Root setup, library loading, PAL structures, and why direct PAL access was needed.

## Root check, library path and dynamic loading

### Startup order
1. Validate arguments and require root (user ID or effective user ID must be zero).
2. Prepare the vendor library path.
3. Open `/dev/null` read-only. Its descriptor is used later as `alloc_handle`.
4. `dlopen("/vendor/lib64/libpalclient.so", RTLD_NOW)`.
5. Resolve functions with `dlsym`.

### The re-exec step
If `/vendor/lib64` is missing from `LD_LIBRARY_PATH` and `UPLINK_REEXEC` is unset, the program prepends it, sets `UPLINK_REEXEC=1`, and re-executes `/proc/self/exe` with the same arguments. The new environment applies at process start. This is what let an executable in `/data/adb/ksu/bin` load the vendor library and its dependencies. The marker stops repeated re-execs.

### Symbols
| Symbol | Role |
|---|---|
| `pal_init` | Initialize the client (required) |
| `pal_stream_open` | Open the in-call music stream (required) |
| `pal_stream_start` | Start (required) |
| `pal_stream_write` | Submit PCM (required) |
| `pal_stream_stop` | Stop (required) |
| `pal_stream_close` | Release the handle (required) |
| `pal_stream_set_volume` | Set gain (optional) |
| `pal_deinit` | Deinitialize (optional) |

### Signals
`SIGINT` and `SIGTERM` set a stop flag. The socket helper also ignores `SIGPIPE`, so a broken socket shows up as a transport error. Blocking calls can delay the response to a stop request.

## The PAL structures and their layout

The code declares a small part of the vendor ABI itself, with `#pragma pack(push, 1)` and explicit padding. The vendor library receives pointers to these, so offsets must be exact. Sizes assume a 64-bit ABI.

### pal_channel_info (66 bytes)
`channels` at 0x00 (2 bytes), `ch_map` at 0x02 (64 bytes). Mono sets `channels=1` and `ch_map[0]=1`. Stereo file input also sets `ch_map[1]=2`.

### pal_media_config (80 bytes)
`sample_rate` 0x00, `bit_width` 0x04, `aud_fmt_id` 0x08, `ch_info` 0x0C (66 bytes), `pad` 0x4E (2 bytes). Filled with the rate, bit width 16, and format 1 (PCM S16_LE).

### pal_stream_attributes (216 bytes)
`type` 0x00, `info` 0x04 (44 bytes, left zero), `flags` 0x30, `direction` 0x34, `in_media_config` 0x38, `out_media_config` 0x88.

### pal_buffer (72 bytes)
`buffer` 0x00, `size` 0x08, `offset` 0x10, `ts` 0x18, `flags` 0x20, `pad` 0x24, `metadata_size` 0x28, `metadata` 0x30, `alloc_handle` 0x38, `alloc_size` 0x3C, `alloc_offset` 0x40, `pad2` 0x44. Zero-initialized, then `buffer`, `size` and `alloc_handle` are set.

### Why /dev/null is in alloc_handle
During IPC marshalling, the PAL client tries to duplicate this descriptor. An invalid one failed that step. The samples travel through the `buffer` pointer, and `/dev/null` just provides a valid handle.

## Why direct PAL access was needed

### The gap
Android's audio policy exposed a `Telephony Tx` device and an `incall_music_uplink` output. A framework audio track reached that output with the in-call music flag, and AudioFlinger reported samples being written.

At the vendor boundary, `audio.primary.taro.so` mapped that case to generic low-latency playback. Tracing showed stream type 8 (`PAL_STREAM_GENERIC`) with no device, and then `pal_stream_open` failed with -22.

### The fix
Calling the PAL client directly lets the program ask for the specific in-call music type, 7. The vendor's `StreamInCall` code then builds the in-call path.

### The traced stack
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

### Firmware-specific graph details
The historical trace tied this injection to `PCM114`, `Incall_Music`, graph key `0xA1000000=0xA1000013`, and subgraph ID `0xB00000D6`. The existing call uplink was `Voice_Call_Tx`, key value `0xB1000007`. These explain what was observed under the API on that device. They are not a stable contract.
