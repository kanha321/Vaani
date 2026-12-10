# Root Uplink Audio Injector (`uplink_play`)

Lightweight native arm64 CLI binary that injects audio into active cellular/IMS call uplink on this device (`marblein` / `taro` / `ukee`) via Qualcomm PAL `PAL_STREAM_VOICE_CALL_MUSIC` (`type = 7`, `dir = 1`, `Incall_Music`).

## Install onto device

```bash
ANDROID_SERIAL=10.173.17.223:5555 ./install.sh
```

This compiles `uplink_play.c` with on-device Termux `clang` and installs directly onto KernelSU's root `$PATH`:
- `/data/adb/ksu/bin/uplink_play` (native arm64 binary — must run as root)
- `/data/adb/ksu/bin/uplink_play.sh` (convenience wrapper with automatic `ffmpeg` decoding for MP3/M4A/OGG/FLAC)

## Usage (while a cellular call is active)

From Termux or ADB root shell (`su`), no full path is required:

Built-in 1 kHz test tone (3 seconds):
```bash
su -c "uplink_play --tone 1000 --duration 3 --volume 0.7"
```

Play a 16-bit PCM WAV file directly:
```bash
su -c "uplink_play /sdcard/Download/clip.wav"
```

Loop a WAV file 3 times at 50% gain:
```bash
su -c "uplink_play -l 3 -v 0.5 /sdcard/Download/clip.wav"
```

Play MP3 / M4A / OGG / OPUS / FLAC using the wrapper (decodes on the fly via Termux `ffmpeg` to 48 kHz mono S16_LE PCM and pipes into `uplink_play`):
```bash
su -c "uplink_play.sh /sdcard/Download/song.mp3"
```

Via ADB from your computer:
```bash
adb shell 'su -c "uplink_play --tone 880 -d 2 -v 0.5"'
```

## Notes & Limitations
- Works for **cellular/IMS voice calls** (`Voice_Call_Tx`). Does **not** inject into VoIP app calls (`MODE_IN_COMMUNICATION`, e.g. WhatsApp/Meet).
- Must execute as **root (`su`)** because Enforcing SELinux blocks non-hal apps/shell from `vendor.qti.hardware.pal::IPAL` and `/vendor/lib64/libpalclient.so`.
- Press `Ctrl+C` (`SIGINT`/`SIGTERM`) to stop playback early and cleanly close the PAL stream.
