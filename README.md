# Vaani

Vaani is an Android voice assistant that uses Gemini Live to handle cellular phone calls and carry out conversations on your behalf. It runs in vDialer, with vContacts and vMessages available as companion apps.

[Download the latest release](https://github.com/kanha321/Vaani/releases/latest) · [Release notes](https://github.com/kanha321/Vaani/releases) · [License (GPL-3.0-or-later)](LICENSE)

> [!WARNING]
> **Disable all other call recording apps and services before using Vaani for cellular calls.** This includes [BCR (Basic Call Recorder)](https://github.com/chenxiaolong/BCR), built-in automatic call recorders and other apps that capture cellular call audio.
>
> BCR uses Android's `AudioRecord` with cellular voice-call, uplink or downlink audio sources. These can compete with Vaani's native call-audio capture stream, preventing Vaani from hearing the caller or starting its audio bridge. On Qualcomm PAL devices, this can surface as a `Downlink blocked (rc=-22)` error.
>
> Turn off BCR's **Call recording** setting and disable similar recording features in other apps. End any active call before testing Vaani.

## Supported devices

| Device | Android | Cellular audio backend | Availability |
| --- | --- | --- | --- |
| POCO F5, India variant (`23049PCD8I`, `marblein`) | Android 17, build `CP2A.260605.016` | Qualcomm PAL, `taro` platform, `ukee` audio SKU | [v1.0.0-marble](https://github.com/kanha321/Vaani/releases/tag/v1.0.0-marble) |
| Realme XT (`RMX1921`) | Android 15, build `AP4A.250105.002` | Qualcomm TinyALSA, `sdm710`, SIM 1 VoLTE | [Development branch](https://github.com/kanha321/Vaani/tree/dev) |

The POCO F5 release was tested on physical hardware with KernelSU and enforcing SELinux. Realme XT development has verified uplink injection and microphone-only mute during actual cellular calls. The published POCO F5 APKs target its PAL audio backend.

Cellular support is device-, firmware-, root- and carrier-dependent. Other combinations remain unverified. The scope is cellular/IMS voice calls. The APK minimum is Android 12 (API 31). Practice call and Personal Live use ordinary handset audio and can be used without root on compatible Android devices.

## Installation

### 1. Requirements

- A compatible Android phone and internet access.
- A Gemini API key with access to the configured Live model. Obtain one from [Google AI Studio](https://aistudio.google.com/apikey).
- For actual cellular call assistance, a supported rooted phone with KernelSU installed and working.

### 2. Install the APK

1. Open the [GitHub Releases page](https://github.com/kanha321/Vaani/releases/latest) on your phone.
2. Download the vDialer APK for your device. The currently published APK is [vDialer-v1.0.0-marble.apk](https://github.com/kanha321/Vaani/releases/download/v1.0.0-marble/vDialer-v1.0.0-marble.apk) for POCO F5.
3. Open the downloaded APK. If Android requests permission to install apps from this source, grant it and complete installation.
4. Launch vDialer. Use **Set Default** to make it your default Phone app and **Grant** to allow the requested call and contact permissions.

vContacts and vMessages are optional companion APKs available with the release. Install matching release builds if you want to use them.

The release includes a SHA256SUMS.txt file for verifying downloads. Android requires matching signing certificates for in-place updates. Save any recordings, transcripts and settings you need before replacing a build signed with a different certificate. Uninstalling an app clears its private data.

### 3. Configure Vaani

1. Open **Settings → Vaani Live AI → Gemini API Key** and enter your key.
2. Under **Live Model**, select a model available to your key. The default is **Gemini 4 Live** with **Minimal** thinking.
3. Open **Tasks → Practice call**, select a scenario and grant microphone permission. Speak as the caller to check the conversation.
4. For Personal Live voice input, use Android's on-device speech recognizer with English (United States) installed. Typed input is also available.

### 4. Install the cellular audio bridge

The native audio bridge is bundled in the vDialer APK and has a built-in one-tap installer.

1. End any active cellular call and check that other call recording services are disabled.
2. Open **Settings → Vaani Live AI → Install cellular audio bridge**.
3. Approve the superuser request in KernelSU.
4. Wait for **Installed and verified**.
5. Place or receive a cellular call and enable Vaani from the in-call controls.

The installer checks root access and hardware compatibility, validates the bundled ARM64 executable, runs its native capability probe and installs it in the KernelSU binary directory. Everything runs on the phone. A separate setup ZIP, Termux and manual compilation are unnecessary.

If the installation reports a root, platform or probe failure, check the corresponding requirement and retry. A successful probe establishes native capability; test a real call to confirm audio reaches the other participant.

### 5. Optional automatic calling permissions

- Enable **Auto-Answer with Vaani** in **Settings → Vaani Live AI** and choose the ring delay and eligible callers.
- Allow notifications and Android's **Alarms & reminders** access for scheduled tasks.

## Privacy

Full destination numbers used for routing and caller matching remain on the device. When the model needs a phone-number hint, Vaani sends at most the last four digits. Gemini receives the audio required for live cellular and Practice conversations, and spoken numbers may be present in that audio. Personal Live voice input uses Android's on-device speech recognizer and sends recognized text to Gemini. Task information and relevant excerpts from explicitly enabled references or previous conversations may also be sent to Gemini.

## Build from source

For development, install Git, JDK 21 (or a compatible Gradle launcher JDK), Android SDK API 37, Platform Tools and Android NDK `27.2.12479018`. The Gradle wrapper is configured to use a Java 25 daemon toolchain.

Clone Vaani and core-framework into sibling directories. To build the published POCO F5 source, check out the release tag. For current development, select the `dev` branch.

```bash
git clone https://github.com/kanha321/Vaani.git Project_Vaani
git clone https://github.com/kanha321/core-framework.git
cd Project_Vaani
git checkout v1.0.0-marble
cd Vaani
./gradlew testDebugUnitTest :dialer:assembleDebug
adb install -r dialer/build/outputs/apk/debug/dialer-debug.apk
```

Set `ANDROID_HOME` to your Android SDK directory and enable USB or wireless debugging before using adb. The NDK builds and bundles the ARM64 cellular bridge during the APK build. The shared framework dependency is version 0.3.1, and Gradle uses the sibling checkout when present.

Use `:contacts:assembleDebug` and `:messages:assembleDebug` to build the companion APKs.

## Documentation

- [Architecture](docs/architecture.md)
- [Dependencies and requirements](docs/dependencies.md)
- [POCO F5 native uplink injection](docs/uplink-injection.md)
- [Realme XT native uplink injection](https://github.com/kanha321/Vaani/blob/dev/docs/uplink-injection-xt.md)
- [Android testing workflow](docs/android-testing.md)

## License

Vaani is licensed under the GNU General Public License, version 3 or (at your option) any later version. See [LICENSE](LICENSE) for the full license text.

The shared [core-framework](https://github.com/kanha321/core-framework) is licensed under Apache License 2.0. Third-party dependencies retain their respective licenses.
