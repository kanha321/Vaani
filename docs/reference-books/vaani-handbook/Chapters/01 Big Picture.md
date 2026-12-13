# 01 Big Picture

What Vaani does in a call, the listening and speaking paths, and what it needs to run.

## What Vaani does in a call

Vaani lets Gemini speak on a normal cellular phone call. The caller hears Gemini's voice as if a person were talking on the other end.

### The pipe idea
A call is a pipe. Your mic feeds call audio, call audio goes to the modem, and the modem sends it to the other person. Android keeps that pipe locked away from ordinary apps.

### The side door
Qualcomm's audio stack has a side door: an in-call music stream. It exists for things like hold music and announcements. With root, Vaani writes Gemini's voice into that stream.

The injected audio joins the call's transmit path after the mic. It is mixed in, compressed by the carrier's voice codec, and sent to the other person.

### The mic is not involved
Handset microphone auto-mute during cellular takeover is a setting. Vaani’s synthesized voice enters the uplink separately from the handset microphone. Audio routing and conditions still affect echo and background noise. Practice call uses the handset microphone and speaker.

### Technical version
- A native program runs as root and loads `/vendor/lib64/libpalclient.so`.
- It opens the stream type `PAL_STREAM_VOICE_CALL_MUSIC` (type 7) with output direction 1.
- It writes signed 16-bit PCM into that stream.
- Qualcomm's vendor audio stack attaches the stream to the call's transmit graph.

### Limits to remember
- It works during an active cellular or IMS voice call. A VoIP capture test did not receive the injected tone.
- Feeding 48 kHz PCM into the stream does not make the call 48 kHz end to end. The carrier's negotiated codec decides the real bandwidth.
- The details come from one device image. Other firmware may behave differently.

## Listening and speaking: the two paths

Vaani has two separate paths.

### Speaking path (Gemini into the call)
1. Gemini replies.
2. The reply is converted for the call (format and rate).
3. It is injected into the call through the in-call music stream.
4. The caller hears Vaani.

Details are in the speaking-path chapter.

### Listening path (caller to Gemini)
1. The caller speaks.
2. Incoming call audio is captured.
3. It is converted to the format Gemini expects.
4. Gemini hears it.

The caller's voice is never sent back into the call, so the caller does not hear an echo of themselves.

### Where the detailed notes stop
The native tools documented in this library cover the speaking direction (TX) only. The listening side is described here at overview level. The socket helper also resolves read-related PAL functions because the same executable implements additional native modes, but those modes are not documented here.

## What Vaani needs to run

### The proven platform
- Phone: Poco F5, model 23049PCD8I.
- Device identity `marblein`, Qualcomm platform `taro`, vendor configuration `ukee`.
- Root through KernelSU, with SELinux enforcing.

### Conditions the native code relies on
- **An active cellular or IMS voice call.** It provides the live voice graph that receives the audio.
- **Root execution through `su`.** Both programs refuse to run if the user ID and effective user ID are both non-zero.
- **A compatible `/vendor/lib64/libpalclient.so`.** It supplies the PAL client API.
- **The matching 64-bit ABI.** The locally declared structures and function pointers assume it.
- **Linker access to vendor libraries.** The program must be able to load the PAL client and its dependencies.
- **A valid file descriptor in `pal_buffer.alloc_handle`.** The PAL client's IPC marshalling needs it.
- **PCM with matching rate, bit depth and channels.** Otherwise PAL misreads the bytes.

### Root is not enough on its own
Having root user ID and having SELinux permission to reach the PAL service are separate conditions. The KernelSU domain that was investigated could find the PAL service. Another root implementation or firmware needs its policy and libraries checked.

### Treat device facts as evidence
Hardware identifiers, graph IDs and measurements come from one device image. The source code defines the current behavior. After a ROM update, recheck everything.
