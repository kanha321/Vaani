# Features & Project Scope

Functional record of implemented capabilities and the minimal base dialer scope. This document describes what features exist and how they work (never use this file for changelogs or bug-fix history).

---

## 1. Base Dialer Scope (Minimal App — Planned)
A simple, reliable Android Dialer with no bloat or fancy add-ons:

1. **Default Dialer Role & Telecom Integration:**
   - Prompts once to set as default dialer (`RoleManager.ROLE_DIALER`) when needed for `InCallService` control.
   - Supports placing calls via `TelecomManager` (including SIM account selection when dual-SIM is active).
2. **Keypad (Dial Pad):**
   - Standard numeric DTMF dial pad (`0–9`, `*`, `#`, `+`), backspace/long-press clear, paste, and call button.
3. **Recents (Call Log):**
   - Chronological list of incoming, outgoing, and missed calls from `CallLog.Calls`, with resolved contact names, timestamps, durations, and one-tap redial.
4. **Contacts:**
   - Clean searchable list of phone contacts with numbers from `ContactsContract`, tapping to dial.
5. **Minimal In-Call & Incoming Call Screen (`InCallService`):**
   - Displays caller name/number, call state (`Dialing`, `Ringing`, `Active`, `Holding`, `Disconnected`), and live call timer.
   - Essential controls only: Answer, Decline/End Call, Mute Mic, Audio Route (Earpiece / Speaker / Bluetooth), and In-Call DTMF keypad.
   - Sticky ongoing/incoming call notification (`CATEGORY_CALL`).

### Explicitly Out of Scope for the Base Dialer
No SMS/messaging client (even though `Ever-Dialer` bundles SMS), no call recording UI, no contact notes, no pop-up overlays, no themes store, and no root/AI hooks until the base dialer itself is solid and verified.

---

## 2. Implemented Tools (`uplink-cli/`)
### Cellular Call Uplink Audio Injector (`/data/adb/ksu/bin/uplink_play`)
- Injects raw signed 16-bit LE PCM, uncompressed 16-bit mono/stereo WAV files, or generated sine tones (`--tone`) directly into an active cellular/IMS call's **`Voice_Call_Tx`** uplink via Qualcomm PAL `PAL_STREAM_VOICE_CALL_MUSIC` (`Incall_Music`, `PCM114`).
- Supports volume gain (`-v 0.0..1.0`), looping (`-l`), stdin raw PCM streaming (`--raw -`), configurable DSP write chunks (`--chunk-ms`), and clean `SIGINT`/`SIGTERM` stop/close teardown.
- Companion wrapper (`/data/adb/ksu/bin/uplink_play.sh`) decodes compressed formats (`.mp3`, `.m4a`, `.ogg`, `.opus`, `.flac`) on the fly via Termux `ffmpeg` to 48 kHz mono S16_LE PCM.
- Scoped strictly to cellular/IMS voice calls; requires KernelSU root (`su`) and does not inject into `MODE_IN_COMMUNICATION` VoIP apps.
