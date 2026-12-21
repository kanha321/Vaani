# Vaani

Vaani is an Android voice assistant that can handle cellular calls, make calls with a task you give it, and pick up unfinished tasks when someone calls back. It uses Gemini Live for conversation and runs inside vDialer (`com.kanhaji.vaani.dialer`). Start with **Practice call** to hear how Vaani responds without placing a real call.

## What Vaani can do

| Mode | What it does |
| --- | --- |
| **Cellular call assistance** | Answer an incoming call with Vaani, hand her an active call, or let her answer eligible calls after a ring delay. She adapts her opening to how she joined and listens for a pause on handoff. You can take over at any time. |
| **Personal Live** | Ask by voice or text to call someone now or later with a goal. Vaani resolves recipients locally, asks for clarification when several names or numbers match, and lets you review the recipient, timing, and goal before confirming. |
| **Tasks and callbacks** | Give Vaani a goal, a calling window, and any facts or limits she should use. An unanswered scheduled call can retry within the approved window and attempt limit. An unsuccessful **Call now** task waits for a callback without retrying automatically. |
| **Practice call** | Play the other person in an incoming call, handoff, or outbound task. Practice shares the cellular conversation setup and uses the phone’s microphone and speaker. It saves a transcript so you can review what happened. |

Try asking Personal Live, “Call Alex in five minutes and remind him about the project.”

Vaani aims for short, conversational turns in relaxed Indian English and can follow the other person into Hindi or Hinglish. If you give a flexible appointment window, she asks what time works for the other person first and uses your window if needed. During ordinary silence she can check in once after about eight seconds. A request to wait follows a separate hold timer.

### When a task is unfinished

If Vaani cannot connect, the task stays available in **Tasks** for an eligible retry or a callback. Tasks waiting for a callback have no automatic expiry. vDialer matches the incoming number on the device and follows your existing auto-answer settings.

- If you answer and exactly one task matches, vDialer marks it handled. With several matches, you choose which task you handled.
- If Vaani answers and several tasks match, she asks what the caller is returning the call about and continues only when one task is clearly identified.
- Callback context retains the original date and time zone. A time that has passed stays in the past, even if the caller rings back days later.

### What Vaani can reference

- **Previous calls.** In **Settings → Vaani Live AI → Assistant Instructions → Call handling**, enable **Use previous call transcripts**. On an eligible cellular call, Vaani can retrieve redacted excerpts from up to two completed calls with the current number when earlier context is needed. vDialer selects the caller locally. The lookup takes no name or phone number from Gemini.
- **Reference books.** In **Assistant Instructions → Reference library → Import book**, select one index and one or more chapter files in Markdown or plain text. vDialer saves a private copy. Select whole books for Personal Live or opt in separately for Call handling, which shares the selection with Practice. Gemini receives a small catalog of selected entries at session start and retrieves file contents when a question needs them.

Reference lookups and previous-call retrieval currently require **Gemini 4 Live** with **Minimal** thinking. Personal Live and Call handling have separate instruction editors.

### What goes to Gemini

Gemini Live receives the audio needed for cellular and Practice conversations. Personal Live voice input uses Android’s on-device recognizer and sends the resulting text to Gemini. Vaani keeps full destination numbers used for routing and matching local. Where the model needs a number hint, vDialer supplies at most the last four digits. Someone who speaks a number aloud during a streamed call can still include it in the audio sent to Gemini. Relevant task context, selected reference metadata, and requested excerpts can also be sent during a session.

## Install and try Vaani

### 1. Build and install vDialer

You need Git, a JDK to start Gradle, and the Android SDK with API 37, Platform Tools (`adb`), and Android NDK `27.2.12479018`. Gradle uses the NDK on the computer to build and package the Android ARM64 audio bridge. The verified workstation uses JDK 21 to launch the Gradle wrapper, which is configured to use a JDK 25 daemon toolchain. The APK declares Android 12 (API 31) as its minimum. See the device scope below for the cellular audio requirement.

Clone the app and its shared framework into sibling directories. With your Android SDK configured in `ANDROID_HOME`, run these commands on the computer.

```bash
git clone https://github.com/kanha321/Vaani.git Project_Vaani
git clone https://github.com/kanha321/core-framework.git
cd Project_Vaani/Vaani
./gradlew :dialer:assembleDebug
adb devices
adb install -r dialer/build/outputs/apk/debug/dialer-debug.apk
```

Enable USB debugging or pair Wireless debugging on the phone before installing. The APK can also be copied to the phone and opened with Android’s package installer. vDialer is the only Vaani APK needed for this setup.

### 2. Configure Gemini and start a Practice call

1. Open vDialer and go to **Settings → Vaani Live AI → Gemini API Key**. Enter a key from [Google AI Studio](https://aistudio.google.com/apikey) with access to the configured Live model. Vaani needs an internet connection.
2. Open **Tasks → Practice call**, pick a scenario, and allow microphone access. Speak as the person on the other end of the call. To talk to Vaani as yourself, open **Vaani Assistant** from the home screen.
3. For voice input in Personal Live, use an Android on-device speech recognition service with English (United States) installed. Typed input is available if local recognition is unavailable.

Practice and Personal Live conversations use standard handset audio and work without the root audio bridge.

### 3. Enable AI on actual cellular calls

1. On a compatible rooted device, open **Settings → Vaani Live AI → Install cellular audio bridge**.
2. Approve the superuser request in KernelSU if prompted. vDialer checks the device's native audio interface and installs the bundled bridge. This step runs entirely on the phone.
3. Make vDialer the default **Phone app**, grant its call permissions, and try Vaani takeover on a real call. For automatic pickup, enable **Auto-Answer with Vaani** and choose the ring delay and eligible callers. Grant Android’s **Alarms & reminders** access and allow notifications if you use scheduled Tasks.

## Tested device and scope

| | Verified environment |
| --- | --- |
| **Phone** | POCO F5, India variant (`23049PCD8I`, `marblein`) |
| **OS** | Android 17 (API 37), build `CP2A.260605.016` |
| **Cellular audio** | Qualcomm Snapdragon 7+ Gen 2 (`SM7475`, board platform `taro`, vendor audio SKU `ukee`), Qualcomm PAL, KernelSU root, SELinux enforcing |
| **Manual checks** | Practice conversations and real cellular calls on the physical device. On December 14, 2026, a cellular trace confirmed an on-demand previous-call lookup, and the answer matched the earlier saved transcript. |
| **Host checks** | `./gradlew testDebugUnitTest :dialer:assembleDebug` completed successfully with clean copies of Vaani and the sibling core-framework source. |

Real-call AI is currently a device-specific implementation for cellular/IMS voice calls. VoIP apps are outside its scope. The Android 12 minimum is an APK requirement. Cellular audio also depends on the phone’s vendor audio stack, ROM, carrier, and root setup. Practice exercises the conversation itself. Real calls on the tested hardware exercise the audio bridge, routing, and Telecom.

The Realme XT development build targets **RMX1921, Android 15, KernelSU Next, and SIM 1 VoLTE**. It uses TinyALSA instead of PAL. Keep Android call mute off while Vaani speaks, since that control also silences injected speech. The standalone uplink path was verified previously. Live two-way audio in vDialer is pending verification.

## Further reading

- [Architecture](docs/architecture.md)
- [Cellular audio uplink](docs/uplink-injection.md)
- [Reference library design](docs/gemini-live-library-plan.md)
- [Android testing workflow](docs/android-testing.md)
