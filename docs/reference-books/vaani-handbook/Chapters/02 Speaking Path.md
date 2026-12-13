# 02 Speaking Path

How Gemini's voice is prepared, formatted and written into the call.

## Preparing Gemini's voice for the call

Gemini's audio cannot go straight into the call. It passes through four steps.

1. Gemini's reply arrives as 24 kHz audio in small chunks.
2. It is converted to 48 kHz, the rate the call path is configured for.
3. It is buffered in a small queue that smooths timing so playback does not stutter.
4. It is cut into 20 ms pieces, ready to write.

### Interruptions
If the caller interrupts, the buffer is cleared so Vaani stops talking. In the native helper this is the flush message. Audio already handed to the call path is not recalled, so a short tail may still be heard.

### Why 20 ms
At 48 kHz mono, 20 ms is 960 samples, or 1,920 bytes. On the observed firmware, PAL consumed one such block about every 20 ms, which matches real time.

### Related files
- Exact byte format: The PCM format and byte math in this chapter.
- Ring buffer and flush behavior: vaani_audio_bridge: the live socket helper.

## The PCM format and byte math

### The common format
- Sample rate: 48,000 samples per second
- Channels: 1 (mono)
- Encoding: signed 16-bit PCM, little-endian
- Bytes per sample: 2
- Bytes per second: 96,000

A sample ranges from -32768 to 32767. For example, sample 1000 is hex `0x03E8` and appears in the stream as bytes `E8 03`.

### The formula
`bytes = seconds x sample_rate x channels x bytes_per_sample`

| Duration (48 kHz mono) | Samples | Bytes |
|---|---|---|
| 10 ms | 480 | 960 |
| 20 ms | 960 | 1,920 |
| 40 ms | 1,920 | 3,840 |
| 1 second | 48,000 | 96,000 |
| 3 seconds | 144,000 | 288,000 |
| 5 seconds | 240,000 | 480,000 |

### Stereo
Stereo interleaves left and right samples, so a frame is four bytes. The file injector supports mono or stereo. The socket helper is fixed to mono.

### Mismatch effects
- Wrong sample rate: duration and pitch change.
- Wrong channel count: PAL groups the sample values wrongly.
- Compressed or container bytes in the stream: noise.

### Carrier note
The rate describes what goes into PAL. The carrier's voice codec decides the end-to-end bandwidth.

## Opening the stream and writing audio into the call

### Step by step
1. **Fill the stream attributes.** Type 7 (`PAL_STREAM_VOICE_CALL_MUSIC`), direction 1 (output). Both media configurations describe the PCM: 48 kHz, 16-bit, format 1 (S16_LE), mono with channel map starting at 1.
2. **Open the stream** with `pal_stream_open`, passing zero devices, zero modifiers and no callback. Success means a zero return and a non-null handle.
3. **Optionally set volume** with `pal_stream_set_volume`. The command line clamps the value to 0.0 to 1.0. The streaming worker asks for 1.0. Neither program checks the result.
4. **Start** the stream with `pal_stream_start`.
5. **Write blocks** repeatedly with `pal_stream_write`.
6. **Stop and close** at the end. Deinit is optional.

### Why no devices or session setup
The in-call stream attaches to the existing call context. The `info` array in the attributes stays all zero. The injector does not create a voice session and does not set a VSID.

### Each write
Each write uses a zeroed `pal_buffer`. The helper fills `buffer` (the sample pointer), `size`, and `alloc_handle` (an open `/dev/null` descriptor, needed by the IPC marshaller). If PAL accepts only part of a block, the code advances the pointer and retries the rest. A zero or negative result ends playback as an error.

### Pacing
There is no explicit sleep. On the observed firmware, PAL accepted roughly one 1,920-byte block per 20 ms, so PAL sets the real-time pace. Changing the chunk size changes submission granularity only.

### Direction matters
On this firmware, using the input direction with this stream type crashed the audio service. Working code uses direction 1.
