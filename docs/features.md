# Features & Project Scope

Functional record of implemented capabilities and the minimal base dialer scope. This document describes what features exist and how they work (never use this file for changelogs or bug-fix history).

---

## 1. Base Dialer (`Vaani/`)
A simple, reliable Android Dialer built on `core-framework` (Navigation 3, `AppTheme`, `AnimatedBackground`, `ShellScaffold`, `ScreenScaffold`, and `feature:settings`) with no bloat:

1. **Default Dialer Role & Telecom Integration (`telecom/`):**
   - Prompts to set Vaani as default dialer (`RoleManager.ROLE_DIALER`) and requests runtime phone/contacts/call-log permissions via `SetupBanners`.
   - Places calls via `TelecomManager`, handles `tel:` `ACTION_DIAL`/`ACTION_VIEW` intents in `MainActivity`, and supports dual-SIM account selection (both pre-dial on Keypad and Telecom `STATE_SELECT_PHONE_ACCOUNT` modal).
2. **Keypad (`ui/keypad/`):**
   - Standard numeric DTMF dial pad (`0–9`, `*`, `#`, long-press `+`), backspace/long-press clear, clipboard paste, DTMF `ToneGenerator` audio + haptic feedback, dual-SIM switcher, and T9 contact suggestions.
3. **Recents (`ui/recents/`):**
   - Chronological list from `CallLog.Calls` with duplicate-row collapsing, resolved contact names, timestamps, durations, SIM slot indicators, filter chips (`All`, `Missed`, `Incoming`, `Outgoing`), search, swipe/button entry deletion, and one-tap redial.
4. **Contacts (`ui/contacts/`):**
   - Searchable alphabetical list (favorites pinned first) from `ContactsContract.CommonDataKinds.Phone`, tapping to dial directly or choose from a multi-number picker dialog.
5. **In-Call & Incoming Call Experience (`VaaniInCallService` + `InCallActivity`):**
   - Displays caller name/number, call state (`Choose SIM`, `Dialing`, `Incoming call`, `Active`, `On hold`, `Disconnecting`, `Call ended`), SIM badge, and live elapsed timer.
   - Controls: Answer, Decline/End Call, Mute Mic, Audio Route (`Earpiece` / `Speaker` / `Bluetooth` / `Wired Headset` via `CallEndpoint` on API 34+ and `CallAudioState` on API 31–33), Hold/Resume, and In-Call DTMF keypad.
   - Pinned `CATEGORY_CALL` `CallStyle` foreground notification with chronometer and token-protected notification actions.
6. **Appearance & Gemini AI Settings (`feature:settings` + `ui/settings/`):**
   - Integrated `SettingsScreen` appearance/theme options from `core-framework` (MaterialKolor theme mode, seed color, palette style, AMOLED mode, animated backgrounds, parallax, and UI scaling).
   - **Gemini AI** section (`VaaniSettingsScreen`) storing an encrypted **Gemini API Key** via `KSafeProvider.secure`, Live model (`gemini-4-live` default, `gemini-4-live-translate`, `gemini-3.8-live`, `gemini-3.8-live-extended-thinking`), Thinking level (`MINIMAL` default for `gemini-4-*`), Voice (`Puck` default), custom system instructions, optional local monitor `AudioTrack`, and auto-mute microphone toggle.
7. **Gemini Live Call Assistant (`ai/` + `ui/incall/`):**
   - **Answer with Gemini** action on incoming (`RINGING`) calls that pre-connects Gemini Live WebSocket in parallel with Telecom answer, opens the root audio bridge on `ACTIVE`, optionally mutes the handset mic, and triggers a spoken caller-aware opening greeting.
   - **Let Gemini Talk / Take Over** toggle and real-time caller/Gemini transcript panel (`AiTranscriptPanel`) during `ACTIVE` calls, with barge-in ring-buffer flushing on `serverContent.interrupted` and clean session teardown on call end or user takeover.

### Explicitly Out of Scope for Current Milestone
No SMS/messaging client, no post-call WAV recording storage UI, and no multi-party call merging UI yet.

---

## 2. Implemented Tools (`uplink-cli/`)
### Cellular Call Uplink Audio Injector (`/data/adb/ksu/bin/uplink_play`)
- Injects raw signed 16-bit LE PCM, uncompressed 16-bit mono/stereo WAV files, or generated sine tones (`--tone`) directly into an active cellular/IMS call's **`Voice_Call_Tx`** uplink via Qualcomm PAL `PAL_STREAM_VOICE_CALL_MUSIC` (`Incall_Music`, `PCM114`).
- Supports volume gain (`-v 0.0..1.0`), looping (`-l`), stdin raw PCM streaming (`--raw -`), configurable DSP write chunks (`--chunk-ms`), and clean `SIGINT`/`SIGTERM` stop/close teardown.
- Companion wrapper (`/data/adb/ksu/bin/uplink_play.sh`) decodes compressed formats (`.mp3`, `.m4a`, `.ogg`, `.opus`, `.flac`) on the fly via Termux `ffmpeg` to 48 kHz mono S16_LE PCM.
- Scoped strictly to cellular/IMS voice calls; requires KernelSU root (`su`) and does not inject into `MODE_IN_COMMUNICATION` VoIP apps.

### Full-Duplex Call Audio Bridge (`/data/adb/ksu/bin/vaani_audio_bridge`)
- Connects over an abstract `AF_UNIX` socket verified by UID `0` peer credentials (`RootCallAudioBridge`).
- Captures caller downlink PCM via `PAL_STREAM_VOICE_CALL_RECORD` (`DL_ONLY`) opened at `48 kHz` mono S16_LE (since `16 kHz` returns unpaced zeros on `taro` PAL) and decimates 3:1 to `16 kHz` mono for Gemini Live; plays upsampled `48 kHz` mono S16_LE PCM into `PAL_STREAM_VOICE_CALL_MUSIC` from an 8-second silence-filled ring buffer with instant `CMD_FLUSH` barge-in support.
