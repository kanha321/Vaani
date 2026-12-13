# 05 Troubleshooting

Symptom-to-cause checks and how successful injection was proven.

## Symptoms and what to check

- **Root check fails:** run the tool through the intended root environment.
- **`dlopen()` fails:** check that the vendor library exists, the library path at process start, and dependency visibility.
- **PAL symbols do not resolve:** compare the target library with the declared function names and ABI.
- **`pal_init()` fails:** check root-domain access to the vendor PAL service (SELinux).
- **Stream open returns an error:** confirm an active cellular session, type 7, direction 1, the format, and firmware compatibility.
- **Stream starts but the far end hears silence:** check sample energy, the volume request, the real call state, and graph attachment.
- **Wrong pitch or duration:** the raw input rate does not match the `-r` value.
- **Noise:** check bit depth, endianness, frame alignment, channel count, and whether container or compressed bytes reached the PCM path.
- **Repeated gaps:** input starvation, decoder throughput, or ring underrun.
- **Playback jumps forward:** ring overflow dropped the oldest bytes.
- **Growing delay:** backlog in the socket and ring, or PAL consuming slower than the producer.
- **Audio continues briefly after flush:** the worker's current block and samples already accepted downstream still play.
- **Failure after a ROM update:** recheck the PAL ABI, linker policy, SELinux access, stream mappings and supported formats.

### Good to know
The worker reports a write failure when PAL returns zero or negative. The file injector exits with status 1 on write failure. Volume results are unchecked, so confirm real gain by listening or measuring.

## How successful injection was proven

### Method
Generated tones were used because signal energy and frequency can be checked without caring about speech content.

- A framework-only simulated call produced digital zero in capture when there was no real modem voice session.
- An ADSP voice-loopback experiment showed a strong injected tone in uplink capture, with controls near silence.
- The final check used a user-started live carrier call. An 880 Hz tone went through the in-call music stream. A 3-second run wrote 288,000 bytes and a 5-second run wrote 480,000 bytes, which matches 48 kHz mono 16-bit PCM. The far-end person confirmed hearing it.

### What each observation shows
| Observation | What it establishes |
|---|---|
| Library loads, symbols resolve | The process can reach the expected client ABI |
| `pal_stream_open()` succeeds | PAL accepted the attributes and gave a handle |
| `pal_stream_start()` succeeds | The vendor stream is started |
| Positive `pal_stream_write()` | PAL accepted some bytes |
| Expected total byte count | The right duration of PCM was submitted |
| Remote person hears it | The samples reached the far end |

### Log events in the socket helper
- **`uplinkOnset`:** logged when a block with signal (magnitude above 128) follows at least eight quiet 20 ms blocks. The timestamp is taken before the PAL write. It approximates local submission, not what the caller hears.
- **`queueMs`:** ring bytes left after the pop, divided by 96.
- **`ringFlush`:** when the ring was reset. In-flight audio is unaffected.

Carrier and remote-device buffering come after these points.

### Not included
The older device-specific notes (`project_context_handoff.md`) are not part of this library.
