# 17 Settings and Troubleshooting

Gemini setup, instruction scope, and common recovery steps by symptom.

The Gemini API Key, Live model, thinking level, and voice are in vDialer Settings. The key is stored through vDialer’s secure settings. The current source defaults to Gemini 4 Live, Minimal thinking, and Puck voice. The phone’s saved choices may differ. Assistant Instructions has separate Call handling and Personal Live editors. The same screen links to the Reference library. Call handling options also cover auto-answer scope and delay, handset mic auto-mute during AI speech, local monitoring, and recording.

## Common symptoms

- **Personal Live cannot hear me.** Check microphone permission and Android’s on-device speech recognition configuration. This build prefers English (United States) for its offline recognizer. Typed input remains available.
- **The session will not start or speak.** Check the configured Gemini key, network, and available model. For library use, confirm Gemini 4 Live with Minimal or default thinking and a valid reference selection.
- **Practice works but a caller cannot hear Vaani.** The two modes use different audio paths. Inspect the supported device’s cellular audio bridge, root availability, and call state. Use the Audio Bridge Lab and the uplink troubleshooting chapter when appropriate.
- **The schedule was not placed automatically.** Check its status, current calling window, quiet hours, exact-alarm access, auto-dial authorization, default phone role, SIM, and actual attempt history. Confirm a match in Telecom before declaring it connected.
- **The picker hides the Markdown files.** Use Choose chapter folder, navigate to the actual folder on the phone’s internal storage, and confirm Use this folder. Folder selection can hide the individual files while still letting vDialer read them.
- **A reference answer is unavailable.** Check that the relevant book was selected for this session and that the question applies to Personal Live or Practice. Opening the bookshelf alone does not attach documents to a conversation.
