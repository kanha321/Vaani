# Vaani Highlights

This guide covers Vaani capabilities beyond the usual dial pad, placing and receiving calls, and basic call controls. It includes implemented features only; companion apps and optional device-side tools are identified separately.

## AI call assistance

- **Vaani Live** connects Gemini Live to supported cellular calls through Vaani's call audio bridge. It can speak with callers, provide a live transcript, and hand control back to the user.
- Incoming calls can be answered with Vaani, or unanswered calls can be auto-answered after a configurable delay. Settings can limit which callers are eligible; the countdown can be cancelled or the call answered by the user.
- During AI assistance, the user can take over, mute the handset microphone during AI speech, and optionally monitor Vaani through the speaker or earpiece.
- Vaani can use a saved call goal or an immediate task during a call. It can listen for a pause or silence before speaking.
- Gemini Live requires an API key and internet access. Phone-number context is limited: longer numbers are reduced to their last four digits, while shorter numbers and display names containing digits are omitted.

## Personal Vaani Assistant

- Starts a voice or text conversation from Recents. Voice mode can use an installed on-device speech recognizer and language model when available; typed input remains available without speech recognition.
- Finds contacts locally, supports fuzzy matching and learned name corrections, and lets the user choose a contact number. A private-number path is also available.
- Prepares a proposed call for review. The user can clarify or revise its recipient, timing, goal, or other details before confirming a regular or scheduled call.
- Can create a scheduled call through conversation, including confirmation for quiet hours. Full destination numbers are kept local rather than sent to Gemini; assistant tasks share an opaque contact reference and at most the last four digits of a number.

## Goal-based scheduled calls

- Schedules a call within a selected time window and attaches a goal for Vaani Live to use if the call is attempted.
- Supports allowed facts, end conditions, voicemail instructions, and an attempt limit of one to three. Users can inspect the generated task prompt and attempt history, edit or cancel a schedule, or start a due call manually.
- Can authorize an automatic call in the saved window and issue reminders. Saving a schedule requires exact-alarm access and a configured Gemini API key.
- Includes a microphone-based rehearsal of the task prompt before saving.

## Call recordings and AI transcripts

- Records calls on demand or automatically when enabled. Audio is saved as `.m4a`, with both human and Vaani audio when available.
- Lets users choose a recording folder, migrate existing recordings when changing folders, and browse or play recordings independently of call-log entries.
- Keeps recording metadata in Room, imports the previous recording index, and can recover surviving private audio files.
- Saves AI call transcripts separately, with expandable speaker turns and per-entry or clear-all deletion.

## Enriched call history

- Groups consecutive calls to the same number by local date and shows the count for that consecutive group.
- Expanded call cards show available recording or transcript information and provide shortcuts to message the number or view/add its contact. An information dialog surfaces additional call details and artifact information.

## Companion apps

These are separate Vaani apps, not functions of the dialer itself:

- **vContacts** provides contact browsing and management backed by Android's Contacts Provider, including multiple numbers and email addresses, notes, organization, job title, and favorites.
- **vMessages** provides provider-backed SMS and MMS conversations, including multi-recipient threads, image attachments, incoming MMS downloads, and SIM selection when multiple SIMs are available.
- Shared routes connect the apps for contacts, dialing, call history, and messaging, with Android handlers available as fallbacks where supported.

## Advanced cellular-audio tools

- The in-app **Audio Bridge Lab** runs uplink-tone, downlink-capture, and echo-loop checks on supported devices, reporting audio counters and errors.
- Optional root-only tools, separate from the APKs, support cellular-audio bridge operations and playing PCM/WAV audio or tones into an active cellular/IMS call. They require a compatible Qualcomm device and root access.
