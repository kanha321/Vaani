# Vaani Feature Guide

Vaani uses a shared conversational Indian English persona for cellular calls and the personal assistant, with Hindi and Hinglish switching. Assistant Instructions has independent editors for Call handling and Personal Live. Its Reference library imports named books from one required Markdown or plain-text index and one or more required chapter files, selected individually or from a folder. It saves private copies of the complete book in the app’s Room database. A horizontally scrollable bookshelf opens each book’s index and chapters. Book actions replace the index and chapters together or delete the imported book after confirmation. Users select whole books for Personal Live. Call handling has a separate opt-in selection shared by Practice and cellular calls. Gemini 4 Live with Minimal thinking receives a catalog of the selected books and can fetch file contents on demand when the current request needs them. Cellular calls and scheduled-call dry runs support a single hold acknowledgment, a silence check-in and interruption of queued speech. During ordinary silence Vaani checks in once after eight seconds, allowing queued speech to finish. When the caller asks her to wait, the hold timer takes precedence. The selected voice supplies acknowledgments and hesitations.


This document describes capabilities implemented in the Vaani suite and the optional standalone audio tools.

## Suite-wide experience

- All three apps request an Android starting window using their pulsing monochrome launcher icon, app name, loading caption, shared light or dark background and short exit fade. Initial contact, call-history and message loading use a themed outlined card with the same pulsing icon while data is fetched.

- **Three companion apps:** vDialer owns calls and call artifacts, vContacts owns contact management, and vMessages owns SMS/MMS. Each APK has its own package, permissions, and storage; vDialer and vMessages can be selected as the default phone and SMS apps respectively.
- **Shared navigation and appearance:** Apps use the shared core-framework shell, Material 3 appearance settings, and collapsing top bars. Scrolling can collapse the heading and show or hide contextual actions. Back navigation and system bars are handled consistently.
- **Scroll-aware actions:** Primary floating actions in Recents and the message inbox hide after 32 dp of scrolling toward older content, reappear after scrolling 32 dp in the opposite direction, and return immediately at the top.
- **Loading and feedback:** Lists expose loading, empty, and error states where data is fetched. Shared top bars show a thin, delayed progress indicator over the existing layout during background work. Existing content stays in place; only a user-initiated pull-to-refresh in Recents and Contacts offsets the list to reveal refresh feedback, once the top bar is fully expanded. Initial loading uses the themed icon pulse when a dedicated loading screen is needed. Long-running contact, AI, message, and recording actions show progress or feedback; destructive list actions can provide Undo where supported.
- **Companion app navigation:** Vaani apps can open the owning app for contacts, call history, dialing, or messaging. If the companion is unavailable or cannot handle an action, supported routes fall back to Android's contact, dialer, or messaging handlers.

## vDialer

### Setup, dialing, and SIM selection

- Guides the user through setting vDialer as the default phone app and granting phone, contacts, and call-log permissions.
- Accepts Android dial actions and `tel:` links, opening the keypad with the requested number.
- Provides a numeric dial pad for `0–9`, `*`, `#`, and long-press `+`. It supports deleting digits, clearing the entered number, clipboard paste, and DTMF tones with haptic feedback.
- Uses the available SIM accounts for outgoing calls. The user can choose a SIM before dialing; Telecom can also request a phone-account choice during call setup.
- Suggests contacts using T9 matching and supports looking up contacts by phone number.

### Recents and call history

- Shows recent calls grouped by local date, with contact names when available. Consecutive calls to the same number on a date are grouped with their consecutive count.
- Offers All, Missed, Incoming, and Outgoing filters, plus search and one-tap redial. Long-pressing a number copies it.
- Keeps recent-call cards compact until expanded. Expanded cards expose call attempts and available recordings or transcripts, along with actions to message the number, view or add a contact, and open call history.
- Provides an information dialog with available call direction, outcome, number, SIM, time, duration, and linked recording or transcript information.
- Supports deleting the latest call-log attempt with Undo. Removing a call-log entry does not delete its associated recording.
- Shows a contact's call history across their phone numbers and SIMs, organized by date, with older attempts available as the user requests more.
- Lets the user open Recents by default and bring up an inline keypad. The call list remains available above the keypad; entering digits searches matching call numbers and contact suggestions. The keypad, search area, and header animate as the layout changes.

### Calls and in-call controls

- Places and manages cellular calls through Android Telecom, including incoming and outgoing calls, SIM selection, and call-state updates.
- The in-call screen shows the caller, SIM, current call state, and elapsed time. It provides answer, decline/end, mute, hold/resume, audio-route selection, and an in-call DTMF keypad.
- Audio routes include earpiece, speaker, Bluetooth, and wired headset when Android reports them as available.
- Uses a persistent Android call notification with call controls and a call timer.
- Includes an expandable Audio Bridge Lab for uplink-tone, downlink-capture, and echo-loop checks. It reports audio counters and errors and can monitor captured audio locally during supported tests.

### Call recording and transcript history

- Allows a recording to be started or stopped during an active call, and can automatically record calls when enabled in Settings.
- Saves call audio as `.m4a`, including both human and Vaani audio when available. The user can choose a recording folder or return to app-private storage.
- Migrates existing recordings when the recording folder changes. The migration verifies copied files before updating the catalog or removing original files.
- Keeps recording metadata in Room, imports the previous recording index, and can recover surviving private audio files. Recordings remain available independently of call-log deletion.
- Provides a recordings library with playback, older-item loading, per-recording deletion with Undo, and a confirmed option to delete all saved audio.
- Saves AI call transcripts to a transcript history after calls end. Entries show the contact or number, time, duration, and turn count; users can expand them to read the speaker turns, delete entries with Undo, or clear all transcripts.

### Tasks and scheduled calls

- Creates and edits scheduled calls through a four-step flow: choose a contact, set the call window, define the goal, and review the schedule. The flow has its own back stack; backing out of its first step returns to the schedule list.
- Searches contacts by name and offers fuzzy contact suggestions rather than requiring the user to type a number. The user chooses among a contact's phone numbers when needed.
- Uses localized date/time selection and sensible defaults, including a start time, a 10-minute window, a goal, an end condition, and one attempt. Optional details can be skipped. A SIM is selected automatically when only one is available; a choice is shown when multiple SIMs are available.
- For flexible arrangements, Vaani opens with the purpose and an open question about the recipient’s preference, holds the flexible range for later, offers one suitable time if invited, and gives the authorized range when asked or when the first suggestion falls through. The user reviews the full task before dialing.
- Practice call in Tasks can rehearse scheduled and immediate outbound calls, incoming answers, auto-answer, and handoff. It uses the same Live conversation setup, opening, turn handling, tools, and opted-in references as cellular calls. It uses the handset microphone and speaker, simulates ending the call, and saves the received transcript locally.
- Shows the resolved contact name, schedule status, time window, goal preview, and attempt history. The user can edit or cancel a schedule, inspect its generated task prompt, or start a due call manually.
- Can authorize an automatic call in the saved time window. It uses Android's exact-alarm and notification capabilities for scheduling and reminders. When Telecom verifies an outgoing attempt, Vaani Live receives the saved goal, allowed facts, and end condition.
- Lets the user set allowed facts, end conditions, voicemail instructions, and an attempt limit from one to three. Exact-alarm access and a configured Gemini key are required to save a schedule.
- Provides a microphone-based rehearsal of the task prompt before a schedule is saved.

- A verified unanswered scheduled call retries after 15 minutes when the dialing window and attempt limit allow. Busy, failed, and other unsuccessful connections keep the task available for a callback without expiring. When an unanswered call has no eligible retry, it also waits for a callback. Tasks shows the retry time and lets the user close or cancel a waiting task.
- vDialer matches callback numbers locally. If the owner answers, it closes the single matching task or asks which task the owner handled. If the existing auto-answer settings allow Vaani to pick up, she confirms the callback and resumes the task. With multiple tasks, she asks for the topic before retrieving one.
- Task dates and meeting windows are saved separately from dialing times. A confirmed date keeps its original time zone when a callback arrives days later.

- A confirmed **Call now** request with a goal is saved before dialing. If it cannot connect or ends without a recorded outcome, it stays in **Tasks → Waiting for callback**. It has no expiry or automatic retry. **Retry with Vaani** calls again only after the user confirms and keeps the same task.

### Vaani Live for calls

- **Settings → Vaani Live AI → Install cellular audio bridge** installs the bundled Android ARM64 bridge on a supported rooted device. It checks the device's native audio interface before atomically replacing the bridge. This install uses Android’s rooted shell and requires no on-device compiler.
- The Realme XT (RMX1921) uses a TinyALSA backend scoped to SIM 1. Keep the call unmuted while Vaani speaks, since Android call mute on this device also silences the injected audio. Realme XT two-way cellular audio still requires live verification on this build.
- On the Realme XT, **Legacy microphone mute** is an opt-in setting that starts supported Vaani sessions with the Qualcomm mic-only mute control enabled. The in-call Mute button then toggles that control and reflects the bridge’s acknowledged state. The bridge clears its mute when the session ends.
- Connects to Gemini Live during calls to listen and speak through the cellular call audio bridge. The user can let Vaani talk, take over, mute the handset microphone during AI speech, and optionally monitor Vaani locally through the speaker or earpiece.
- Requires a configured Gemini API key and an internet connection.
- Supports answering an incoming call with Vaani. The Gemini session can connect in parallel with answering; once the call is active, Vaani can speak a caller-aware opening greeting.
- Prepares Gemini Live during the last three seconds of eligible auto-answer countdowns and while a verified Vaani task call is dialing. Auto-answer waits up to two additional seconds for Gemini and leaves the call ringing if it remains unavailable. Caller audio and on-demand tools start after the call is active.
- Can automatically answer unanswered calls when enabled. Settings control the ring delay and which callers are eligible; an active countdown can be cancelled or answered immediately.
- Shows a live caller/Vaani transcript, surfaces connection and audio errors, and stops the AI session cleanly when the call ends or the user takes over.
- Can hand off to a saved scheduled-call goal or an immediate task. For outgoing tasks and handoffs, Vaani listens first and can wait for a pause or silence before speaking.
- Limits phone-number context sent for call assistance: numbers longer than four digits are reduced to their last four digits; shorter numbers and display names containing digits are omitted.

- Call handling has an optional **Use previous call transcripts** setting. During an eligible cellular call, Vaani can retrieve redacted excerpts from up to two completed calls with the active number. The device matches the number locally and the tool accepts no caller identity.

### Personal Vaani Assistant

- Opens from the Recents screen as a voice conversation or a text conversation. Voice mode uses an installed on-device speech recognizer and language model when available, speaks replies, and provides microphone, mute, captions, and end-session controls. Typed input remains available without speech recognition.
- Resolves contacts locally and lets the user choose among matching contacts or numbers. It can accept a spoken number and task together, while keeping the full destination on-device.
- Provides a private-number entry path when a destination should not be selected from contacts; Vaani receives only the last four digits for that destination.
- Builds a proposed call for the user to review. The user can revise recipient, timing, goal, or other proposal fields through conversation, then confirm a regular call or a scheduled call.
- Supports clarification and review before acting, including quiet-hours confirmation. Relative schedule times use the device clock; assistant-created schedules default to a five-minute calling window.
- Shares an opaque contact reference and at most the last four digits of a phone number with Live for assistant tasks. Asking Vaani to speak personally starts a regular call.
- Provides local contact aliases and learned name corrections, with Settings to add, inspect, and remove aliases. Contact matching supports variations in spacing, word order, misspellings, adjacent-letter swaps, and phonetic forms.
- Guides the user through microphone startup and listening states, can recover a missed recognition during review, and provides listening cues when supported by the installed speech recognizer.

### vDialer Settings

- Includes the shared appearance options: theme mode, dynamic or custom seed color, palette style, pure-black mode, animated background, parallax, UI scaling, and top-bar style.
- Stores the Gemini API key securely and lets the user select a Live model, thinking level where supported, voice, and custom assistant instructions.
- Controls local audio monitoring, physical-microphone auto-mute, and automatic call answering, including its delay and caller scope.
- Controls automatic call recording and the recording folder.
- Lets the user manage contact aliases and learned corrections.

## vContacts

- The **Vaani instructions** card in contact details expands to edit optional call preferences. vContacts Settings lists saved instructions and can remove or reassign entries for unavailable contacts. vDialer applies the instruction only when the verified cellular number matches one saved contact. Practice can rehearse a selected contact’s preferences.
- Requests contact access and browses the Android Contacts Provider. The list supports name search, loading and empty states, and favorite contacts. Long-pressing a contact offers shortcuts to open its details or start a message.
- Opens contact details with available phone numbers, email addresses, organization, job title, and notes.
- From a contact, the user can call a number, start a message, copy a number, toggle favorite status, and open vDialer history for the contact's phone numbers. If multiple numbers are available, the app offers a number picker.
- Creates, edits, and deletes contacts. Editing supports given and family names, multiple phone numbers and email addresses, number types, favorite status, organization, job title, and notes.
- Handles Android contact view/edit/insert intents and provides a phone-number picker for other apps that request one.
- Uses Android's contact provider and requests write access for creating, editing, favoriting, and deleting contacts.

## vMessages

- Guides the user through making vMessages the default SMS app and granting SMS/MMS, contacts, phone-state, and notification access. If vMessages is not the active SMS app, it can open the system messaging app instead.
- Shows provider-backed conversations with contact names when resolvable, latest-message previews and timestamps, conversation search, and an unread-only filter. The New Message action opens a recipient composer.
- Starts a conversation by entering a phone number or choosing one from vContacts. It also handles multi-recipient threads, Android SMS/MMS intents, and drafts passed by other apps.
- Displays conversation messages grouped by date, distinguishes incoming and outgoing messages, and shows sending or failure status. Failed outgoing messages can be retried or dismissed; long-pressing message text offers copy.
- Sends SMS, including multipart messages, and supports selecting between SIMs when multiple are available.
- Sends image attachments as MMS, downloads incoming MMS, and opens received attachments in an installed app. Sending and downloading states are shown in the conversation.
- Receives SMS/MMS while configured as the default SMS app and stores incoming messages through Android's messaging provider. Incoming SMS notifications open the relevant conversation.
- Provides contact and dialer shortcuts from a single-recipient thread.
- Provides Android messaging fallbacks and shared appearance settings.

## Optional cellular-audio tools

The standalone tools require a compatible Qualcomm device and root access. vDialer bundles the cellular bridge for its in-app installer.

- **`uplink_play`:** Plays PCM/WAV audio or a generated tone into an active cellular/IMS call. Its wrapper can decode supported compressed audio formats through Termux `ffmpeg`. It supports gain, looping, and clean interruption; it does not target VoIP calls.
- **`vaani_audio_bridge`:** Provides the root-only cellular-call audio bridge used by Vaani Live to capture caller audio and play Vaani audio into supported calls. The app uses this boundary rather than directly accessing native cellular audio hardware.
