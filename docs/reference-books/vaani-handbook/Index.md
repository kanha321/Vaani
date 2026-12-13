# Vaani Handbook

Current Vaani capabilities, operating limits, and the technical chapters for cellular audio.

This handbook describes the current Project Vaani implementation as of December 2026. Its chapters explain what the apps can do and what access a Live session actually has. Capabilities depend on installed companions, permissions, settings, device support, and the active session. The five original uplink chapters cover device-specific engineering. Use the later chapters for current user-facing behavior.

## Start here

- [06 Vaani at a Glance](Chapters/06%20Vaani%20at%20a%20Glance.md) — What Vaani is and which capabilities belong to each app.
- [07 Using vDialer](Chapters/07%20Using%20vDialer.md) — Recents, keypad, SIMs, in-call controls, and history.
- [08 Cellular Call Modes](Chapters/08%20Cellular%20Call%20Modes.md) — Answering, auto-answer, takeover, and outbound tasks.
- [09 Conversation and Timing](Chapters/09%20Conversation%20and%20Timing.md) — Greetings, pauses, hold requests, silence, and interruptions.
- [10 Personal Live](Chapters/10%20Personal%20Live.md) — Voice and text, call requests, and confirmation.
- [11 Contact Resolution](Chapters/11%20Contact%20Resolution.md) — Fuzzy matching, aliases, ambiguous matches, and private numbers.
- [12 Scheduled Calls](Chapters/12%20Scheduled%20Calls.md) — Scheduling, attempts, quiet hours, and meeting constraints.
- [13 Practice Calls](Chapters/13%20Practice%20Calls.md) — Rehearsal, recipient role, transcript, and test scenarios.
- [14 Recordings and Transcripts](Chapters/14%20Recordings%20and%20Transcripts.md) — Two kinds of call artifacts, storage, playback, and deletion.
- [15 Reference Library and Privacy](Chapters/15%20Reference%20Library%20and%20Privacy.md) — Import and session access, local data, and Gemini boundaries.
- [16 Contacts and Messages](Chapters/16%20Contacts%20and%20Messages.md) — Companion app capabilities, roles, and fallbacks.
- [17 Settings and Troubleshooting](Chapters/17%20Settings%20and%20Troubleshooting.md) — Model, voice, API key, permissions, and recovery.

- [18 How the Apps Fit Together](Chapters/18%20How%20the%20Apps%20Fit%20Together.md) — Navigation, Android stores, and the device-to-model boundaries.

## Cellular audio engineering

- [01 Big Picture](Chapters/01%20Big%20Picture.md) — The audio paths and tested hardware.
- [02 Speaking Path](Chapters/02%20Speaking%20Path.md) — Converting and delivering speech to the cellular uplink.
- [03 Native Tools](Chapters/03%20Native%20Tools.md) — Standalone playback and the full-duplex audio bridge.
- [04 Internals](Chapters/04%20Internals.md) — Vendor audio interfaces and device-specific implementation.
- [05 Troubleshooting](Chapters/05%20Troubleshooting.md) — Bridge diagnostics and what the original tests established.
