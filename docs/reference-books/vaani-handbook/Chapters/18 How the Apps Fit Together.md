# 18 How the Apps Fit Together

Architecture, Android provider ownership, and boundaries between Live and the device.

## App and data boundaries

The three APKs share core-framework for the shell, appearance, and destination navigation. They share route contracts for actions that cross package boundaries. Companion entry points use versioned explicit intents and signature permissions. Android handlers supply a fallback for supported actions when the owning app is unavailable.

vDialer gets call lifecycle and SIM or audio route state from Android Telecom. Android providers supply call logs and contacts. Room stores schedules, audio catalog metadata, call observations, local name corrections, and the reference catalog. Audio recordings use files addressed by the catalog. Saved transcripts use their own local store. The user’s settings and key are separate from these stores. vContacts writes contacts to Android’s Contacts Provider. vMessages uses Android’s messaging providers for SMS and MMS threads.

## From a request to an action

A screen sends intents to its ViewModel. Domain logic handles policies, draft revisions, matching, and redaction. Data and Telecom adapters perform device reads and writes. The app wires dependencies with Koin. AI components coordinate Live sessions and tool handling. A model tool request proposes an action; it cannot bypass the device’s permission checks, user confirmation, route or SIM selection, and schedule validation.

The Live connection uses Gemini’s bidirectional session. Personal Live uses locally recognized speech or text with its own tools. Practice streams audio from the handset microphone and plays speech on its speaker. Real calls use the call audio bridge for Gemini’s audio input and output. This split explains why Personal Live and rehearsal can succeed on a device whose cellular injection path is unsupported. See the original uplink chapters for the tested hardware and audio path.
