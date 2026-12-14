# Base Dialer — Android Testing & Device Verification Guide

*Kotlin · Jetpack Compose (Material 3) · Koin · Coroutines · StateFlow · Telecom*

---

## 1. Golden Rule
> **Never run a test on an Android device or emulator if it can run on the Host JVM.**  
> Pure models, formatters, immutable reducers, repositories behind fakes, and `StateFlow` ViewModels run on the Host JVM (`<module>/src/test/`) in milliseconds without a phone or emulator.

---

## 2. TDD & Host JVM Testing Stack
Write tests before or alongside every feature module:

```text
<module>/src/
├── main/java/<package>/        # Production code
├── test/java/<package>/        # Fast Host JVM tests (JUnit4 + Truth + Coroutines Test + Turbine + KoinTest)
│   ├── domain/...
│   ├── telecom/...
│   ├── ui/...
│   └── di/KoinGraphVerificationTest.kt
└── androidTest/java/<package>/ # Compose UI semantics tests (only when UI behavior needs framework testing)
```

### Standard Host JVM Verification Command
```bash
JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=/home/kanhaji/Android/Sdk ./gradlew testDebugUnitTest
```

### Required Testing Libraries
- `junit:junit` (JUnit 4 runner)
- `com.google.truth:truth` (fluent assertions)
- `org.jetbrains.kotlinx:kotlinx-coroutines-test` (`runTest` + `MainDispatcherRule`)
- `app.cash.turbine:turbine` (`StateFlow` emission assertions)
- `io.insert-koin:koin-test` and `koin-test-junit4` (DI graph validation)

### Standard Patterns
- **Coroutines & `StateFlow`:** Use a `MainDispatcherRule` (`Dispatchers.setMain(testDispatcher)` / `resetMain()`) and `Turbine` `.test { ... }` to verify exact emission sequences.
- **Koin Validation:** Keep a `KoinGraphVerificationTest` verifying all Koin modules resolve cleanly without missing bindings.

---

## 3. Live Device Testing Rules (CRITICAL)

### Strict Bans
- **NEVER run `adb shell input ...`** (`tap`, `keyevent`, `swipe`, `text`, etc.).
- **NEVER run `adb screencap` or `adb exec-out screencap`** to inspect the UI.
- **NEVER initiate real phone calls or dial contacts** automatically during testing.

### Required User-Driven Verification Workflow
1. Build and verify all Host JVM unit tests (`./gradlew testDebugUnitTest`).
2. Install onto the connected device with `adb install -r ...` and launch the entry Activity with `am start ...` if needed.
3. Tell the user the exact manual step to test on the phone while monitoring `adb logcat` to verify state changes (`Telecom`, `InCallService`, audio routing, errors).


## 4. Suite checks

From `Vaani/`, run `./gradlew :suite-routes:testDebugUnitTest :dialer:testDebugUnitTest :contacts:testDebugUnitTest :messages:testDebugUnitTest`. Build the suite with `./gradlew :dialer:assembleDebug :contacts:assembleDebug :messages:assembleDebug`.

- With all three apps installed, open a contact from vDialer, go to a thread from vContacts, and return to the source with Back. Check cold and warm launches. Then check Android fallback with the respective companion absent or disabled.
- Manually grant the Phone and SMS roles. Verify call controls and Gemini, two-SIM sending where available, incoming SMS/MMS including attachments, notification navigation, and permissions after switching default apps. Keep live calls and messages user-driven.

## Conversational cellular audio

Run the JVM suite before listening trials. Use `-Pvaani.conversationalCalls=false` for a comparison build with local turn gating and explicit Live timing disabled. Use `-Pvaani.callSilenceMs=400`, `600`, or `800` to compare end-of-speech thresholds. Keep the same voice, network, call instructions, and source utterances across each pair. The cellular default is 600 ms.

Use user-initiated dry runs for greetings, corrections, mixed English/Hindi, short interjections, pauses inside numbers, requests to wait and negated requests. Compare the current voice with two other available presets at matched loudness. Return Settings to the user's selected voice afterward.

On the Poco F5 with the corresponding native helper, `adb logcat -s VaaniTiming VaaniBridge` includes monotonic times for the caller's last detected speech frame, the first model chunk, ring flushes and audible uplink onsets. Native onsets use an amplitude threshold following 160 ms of quiet and report queued milliseconds. Pair events within each turn. Exclude intentional holds and compare phone-side timings with synchronized recordings at the consenting far end.

Use at least 100 turns across 10–20 manually initiated calls, including all five activation modes. Target median meaningful reply under 900 ms and p95 under 1.5 s. Check 20 interruptions for an audible stop within 200 ms and no stale continuation. Check 20 hold/false-positive cases including noise, hold music and explicit wait times. For blind listening, randomize 20 matched pairs, ask which felt easier to talk to, and record task accuracy separately. Require 14 candidate preferences and preserved comprehension before changing the default voice.

### Outbound conversation listening checks

Keep the voice and timing settings fixed. In the scheduled-call dry run, give the task a meeting window distinct from the time to dial. Vary the wording across runs. Listen for the following outcomes.

| Recipient or task | Expected behavior |
|---|---|
| Offers an in-range time in the greeting | Use that time without asking again. |
| Asks Vaani to choose | Offer one preferred or suitable time. |
| Declines the proposed time | Give the authorized range and invite an alternative. |
| Offers only an out-of-range time | Leave the arrangement unresolved. |
| Asks for the available range | Answer directly. |
| User specified an exact start | Offer that start. |
| User specified a two-hour event | Preserve its duration. |
| User asked only about availability | Collect the answer without booking. |
| Recipient corrects a detail in Hinglish | Follow the correction and confirm the final detail once. |
| User asked for a reminder | Deliver the reminder and finish when the purpose is met. |

Compare recordings for repeated openings, invented reasons, and premature agreements. Verify the same behavior in a user-driven cellular call with a consenting participant.

### Practice call diagnostics

Use `adb logcat -v threadtime -s VaaniCallTrace VaaniGemini VaaniLiveAudio VaaniReference VaaniTiming AudioTrack` during a user-started rehearsal. The call trace numbers model turns and records app-issued opening and silence cues, first model audio, output suppression, reference request and result status, and turn boundaries. Socket logs identify connection attempts and whether a rotation had a resumption handle. Playback logs report capture and speaker lifecycle, buffer thresholds, and underrun counts at turn boundaries. These diagnostics omit transcript text, reference contents, phone numbers, and credentials.

### Scheduled callbacks and call history

In Practice call, use **Callback about one task** and **Callback about several tasks**. The optional history tool uses synthetic data in these rehearsals. Check that Vaani asks what the caller is returning before opening a task, and that a past meeting slot remains historical.

For device verification, use user-initiated calls to a consenting recipient. Test an unanswered call within a dialing window long enough for a fifteen-minute retry, then a callback after the retry window. Answer one callback personally and let auto-answer handle another. Check hidden numbers and multiple pending tasks. Compare the schedule status, retry time, and selected task in vDialer. The tool diagnostics record timing and result size without transcript text or phone numbers.
