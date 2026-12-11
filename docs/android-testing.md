# Base Dialer — Android Testing & Device Verification Guide

*Kotlin · Jetpack Compose (Material 3) · Koin · Coroutines · StateFlow · Telecom*

---

## 1. Golden Rule
> **Never run a test on an Android device or emulator if it can run on the Host JVM.**  
> Pure models, formatters, immutable reducers, repositories behind fakes, and `StateFlow` ViewModels run on the Host JVM (`app/src/test/`) in milliseconds without a phone or emulator.

---

## 2. TDD & Host JVM Testing Stack
Write tests before or alongside every feature module:

```text
app/src/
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


## 4. Suite and migration checks

From `Vaani/`, run `./gradlew :suite-routes:testDebugUnitTest :dialer:testDebugUnitTest :contacts:testDebugUnitTest :messages:testDebugUnitTest :app:testDebugUnitTest`. Build the suite with `./gradlew :dialer:assembleDebug :contacts:assembleDebug :messages:assembleDebug`. Use `:app:assembleDebug` for the temporary legacy transfer APK.

- With all three apps installed, open a contact from vDialer, go to a thread from vContacts, and return to the source with Back. Check cold and warm launches. Then check Android fallback with the respective companion absent or disabled.
- Manually grant the Phone and SMS roles. Verify call controls and Gemini, two-SIM sending where available, incoming SMS/MMS including attachments, notification navigation, and permissions after switching default apps. Keep live calls and messages user-driven.
- Export from an existing Vaani installation that has call data. Import into vDialer and check recording playback, transcripts, skipped entries, and repeat import. Verify invalid archives are rejected. Keep the old installation until the restored data is verified.
