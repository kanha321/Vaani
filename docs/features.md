# Features & Project Scope

Functional record of the three Vaani apps and the native cellular audio companion.

---

Browse vDialer, vContacts, and vMessages with the same 240 dp expanded heading as Singularity. The heading follows the drag, and list filters scroll with their content. Message threads use shorter headers to leave room for their controls. Back, dialing, and saving actions stay available.

Loading indicators identify call history, recordings, transcripts, contact and phone-picker data, and messages while they load. Contact changes, Gemini connection, and SMS/MMS operations show progress while work is in flight.

## 1. vDialer (`com.kanhaji.vaani.dialer`)
A simple, reliable Android Dialer built on `core-framework` (Navigation 3, `AppTheme`, `AnimatedBackground`, `ShellScaffold`, `ScreenScaffold`, and `feature:settings`) with no bloat:

1. **Default Dialer Role & Telecom Integration (`telecom/`):**
   - Prompts to set Vaani as default dialer (`RoleManager.ROLE_DIALER`) and requests runtime phone/contacts/call-log permissions via `SetupBanners`.
   - Places calls via `TelecomManager`, handles `tel:` `ACTION_DIAL`/`ACTION_VIEW` intents in `MainActivity`, and supports dual-SIM account selection (both pre-dial on Keypad and Telecom `STATE_SELECT_PHONE_ACCOUNT` modal).
2. **Keypad (`ui/keypad/`):**
   - Standard numeric DTMF dial pad (`0–9`, `*`, `#`, long-press `+`), backspace/long-press clear, clipboard paste, DTMF `ToneGenerator` audio + haptic feedback, dual-SIM switcher, and T9 contact suggestions.
   - Open the inline keypad from the floating button on Recents. The header, search field, filters, and keypad animate as the layout changes. Scroll through all calls in the selected filter above the keypad. Entering digits shows matching calls with their call details, recordings, and transcripts where available, plus matching numbers from contacts without a corresponding call. Incoming dial links open the keypad with the supplied number filled in.
3. **Recents (`ui/recents/`):**
   - Grouped Recents from `CallLog.Calls` with a per-number count and the latest matching outcome, resolved contact names, timestamps, durations, SIM slot indicators, filter chips (`All`, `Missed`, `Incoming`, `Outgoing`), search, latest-attempt swipe deletion with Undo, and one-tap redial.
   - Long-press copies a number. Expanding a group reveals its call details and attachments, followed by equal-width Message, Contact, and History buttons. Contact history includes individual attempts across numbers and SIMs. Waveform and document icons mark available recordings and transcripts. Expand an attempt to play its recordings or read the transcript inline. Live Telecom evidence enriches future outcomes; older zero-duration outgoing calls can show “Outcome unavailable.”
   - Room stores recording metadata and audio URIs. The library imports the previous JSON index, recovers surviving private audio files, pages older recordings, and retains recordings until explicitly deleted. Removing a call-log row keeps its audio.

   - Recents opens by default. The keypad button slides down after 32 dp of scrolling toward older calls and returns after 32 dp in the opposite direction or at the top. Recordings, transcripts, and settings stay available in the top bar.
4. **Scheduled call reminders:** Save a number, SIM, time window, and task. Saving authorizes one automatic call in the time window. When Telecom verifies the outgoing attempt, Gemini receives the saved goal, allowed facts and end condition. Older reminder entries can be edited and saved to enable automatic dialing. Preview the task prompt and rehearse it with Gemini using the microphone.
5. **Companion actions:** The Contacts button next to Recents search opens the contacts list. Expand a recent call card to view or add its contact, open a message thread, or browse call history. T9 and caller identification use Android contacts.
6. **In-Call & Incoming Call Experience (`VaaniInCallService` + `InCallActivity`):**
   - Displays caller name/number, call state (`Choose SIM`, `Dialing`, `Incoming call`, `Active`, `On hold`, `Disconnecting`, `Call ended`), SIM badge, and live elapsed timer.
   - Controls: Answer, Decline/End Call, Mute Mic, Audio Route (`Earpiece` / `Speaker` / `Bluetooth` / `Wired Headset` via `CallEndpoint` on API 34+ and `CallAudioState` on API 31–33), Hold/Resume, and In-Call DTMF keypad.
   - Pinned `CATEGORY_CALL` `CallStyle` foreground notification with chronometer and token-protected notification actions.
7. **Appearance & Gemini AI Settings (`feature:settings` + `ui/settings/`):**
   - Integrated `SettingsScreen` appearance/theme options from `core-framework` (MaterialKolor theme mode, seed color, palette style, AMOLED mode, animated backgrounds, parallax, and UI scaling).
   - **Vaani Live AI** section (`VaaniSettingsScreen`) storing an encrypted **Gemini API Key** via `KSafeProvider.secure`, Live model (`gemini-4-live` default, `gemini-4-live-translate`, `gemini-3.8-live`, `gemini-3.8-live-extended-thinking`), Thinking level (`MINIMAL` default for `gemini-4-*`), Voice (`Puck` default), custom call instructions edited on a dedicated screen in Settings, optional local monitor `AudioTrack`, and auto-mute microphone toggle.
8. **Gemini Live Call Assistant (`ai/` + `ui/incall/`):**
   - Call context sent to Gemini includes the last four digits of phone numbers longer than four digits. Vaani omits shorter numbers and display names containing digits from Gemini prompts.
   - Vaani keeps the reason she joined throughout a call: unanswered ringing, a delegated answer, an active-call handoff, an immediate task, or a scheduled task. For handoffs and outgoing tasks she listens first and can open after a pause or three seconds of silence.
   - **Answer with Vaani** action on incoming (`RINGING`) calls that pre-connects Gemini Live WebSocket in parallel with Telecom answer, opens the root audio bridge on `ACTIVE`, optionally mutes the handset mic, and triggers a spoken caller-aware opening greeting.
   - **Let Vaani Talk / Take Over** toggle and real-time caller/Gemini transcript panel (`AiTranscriptPanel`) during `ACTIVE` calls, with barge-in ring-buffer flushing on `serverContent.interrupted` and clean session teardown on call end or user takeover.

9. **Personal Vaani Assistant:** Open the smaller button above the keypad on Recents. Ask “What can you do?” to hear which calling actions Live supports. Live opens in voice mode with English (US) on-device listening, spoken replies, optional captions, microphone mute and end-session controls. The mic resumes after reply audio finishes. If a contact lookup or review returns silently, Live requests the spoken reply once. The keyboard opens the same conversation in text mode. Vaani resolves contacts locally and lets you choose among matching numbers. Live accepts a spoken number and task in one sentence, displays the full destination locally, and shares an opaque reference and at most the last four digits. Asking to speak personally places a regular call. Live interprets full replies during clarification and review. A reply can change several fields while preserving the remaining draft. Compound names match across spacing differences even when the saved contact has additional words, such as “Desh Deepak” and “DeshDeepak Office”. Local fuzzy matching handles misspelled or reordered name words, adjacent letter swaps, and phonetic variants. Contact aliases and primary numbers help resolve names. Contact aliases in vDialer Settings supports nicknames and removal of learned corrections. Quiet-hours calls require explicit approval. After readback, the confirmation window allows eight seconds of silence. When the microphone becomes ready during this window, the user gets the full eight seconds to start answering. Live distinguishes microphone startup, listening, and speech processing, and retries one missed recognition during review. With Google’s on-device recognizer, Live requests muted provider beeps and plays its microphone cues at readiness and the end of listening. An immediate call with a task hands that task to Vaani when the recipient answers. You can also ask Live to call a contact after a delay with a specific task. Review and save the proposed call once. Relative times use the device clock, with a five-minute calling window by default.

## 2. vContacts (`com.kanhaji.vaani.contacts`)

Search and browse contacts, manage favorites, and view or edit contacts in Android’s Contacts Provider. The Add contact floating button opens the contact editor. Open the dialer or a message thread for a selected number. Long-press a contact card to open contact details or start a message. Open vDialer recents filtered to the contact’s phone numbers for call history and recordings.

## 3. vMessages (`com.kanhaji.vaani.messages`)

The New message button slides down after 32 dp of inbox scrolling toward older conversations. It slides back in after 32 dp toward newer conversations or as soon as the list reaches the top.

Browse provider-backed conversations with contact names, timestamps, a search field for conversations and their latest previews, and an unread filter. The inbox, composer, and chat bubbles use filled Material 3 colors from the Vaani theme. Start a thread by phone number or contact. Threads group messages by day, support long-press text copying, and expose the image picker in the composer. vMessages requests the default SMS role and implements outgoing SMS, multipart SMS, SIM selection, SMS delivery, MMS download and image attachment sending, unread indicators, and notification links. The app can open the system messaging handler while its role is inactive.

## 4. Native tools (`uplink-cli/`)
### Cellular Call Uplink Audio Injector (`/data/adb/ksu/bin/uplink_play`)
- Injects raw signed 16-bit LE PCM, uncompressed 16-bit mono/stereo WAV files, or generated sine tones (`--tone`) directly into an active cellular/IMS call's **`Voice_Call_Tx`** uplink via Qualcomm PAL `PAL_STREAM_VOICE_CALL_MUSIC` (`Incall_Music`, `PCM114`).
- Supports volume gain (`-v 0.0..1.0`), looping (`-l`), stdin raw PCM streaming (`--raw -`), configurable DSP write chunks (`--chunk-ms`), and clean `SIGINT`/`SIGTERM` stop/close teardown.
- Companion wrapper (`/data/adb/ksu/bin/uplink_play.sh`) decodes compressed formats (`.mp3`, `.m4a`, `.ogg`, `.opus`, `.flac`) on the fly via Termux `ffmpeg` to 48 kHz mono S16_LE PCM.
- Scoped strictly to cellular/IMS voice calls; requires KernelSU root (`su`) and does not inject into `MODE_IN_COMMUNICATION` VoIP apps.

### Full-Duplex Call Audio Bridge (`/data/adb/ksu/bin/vaani_audio_bridge`)
- Connects over an abstract `AF_UNIX` socket verified by UID `0` peer credentials (`RootCallAudioBridge`).
- Captures caller downlink PCM via `PAL_STREAM_VOICE_CALL_RECORD` (`DL_ONLY`) opened at `48 kHz` mono S16_LE (since `16 kHz` returns unpaced zeros on `taro` PAL) and decimates 3:1 to `16 kHz` mono for Gemini Live; plays upsampled `48 kHz` mono S16_LE PCM into `PAL_STREAM_VOICE_CALL_MUSIC` from an 8-second silence-filled ring buffer with instant `CMD_FLUSH` barge-in support.
