#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ADB_ARGS=()
if [ "${ANDROID_SERIAL:-}" != "" ]; then
    ADB_ARGS=(-s "$ANDROID_SERIAL")
fi

echo "[1/3] Pushing sources to device..."
adb "${ADB_ARGS[@]}" push "$SCRIPT_DIR/uplink_play.c" /data/local/tmp/.uplink_play_build.c >/dev/null
adb "${ADB_ARGS[@]}" push "$SCRIPT_DIR/vaani_audio_bridge.c" /data/local/tmp/.vaani_bridge_build.c >/dev/null
adb "${ADB_ARGS[@]}" push "$SCRIPT_DIR/realme_xt_audio.c" /data/local/tmp/.vaani_xt_audio_build.c >/dev/null
adb "${ADB_ARGS[@]}" push "$SCRIPT_DIR/realme_xt_audio.h" /data/local/tmp/realme_xt_audio.h >/dev/null
adb "${ADB_ARGS[@]}" push "$SCRIPT_DIR/uplink_play.sh" /data/local/tmp/.uplink_play_build.sh >/dev/null

echo "[2/3] Compiling with Termux clang on device and installing to /data/adb/ksu/bin/..."
adb "${ADB_ARGS[@]}" shell 'su -c "
/data/data/com.termux/files/usr/bin/clang -O2 -Wall -Wextra /data/local/tmp/.uplink_play_build.c -ldl -lm -o /data/adb/ksu/bin/uplink_play &&
/data/data/com.termux/files/usr/bin/clang -O2 -Wall -Wextra /data/local/tmp/.vaani_bridge_build.c /data/local/tmp/.vaani_xt_audio_build.c -ldl -lpthread -o /data/adb/ksu/bin/vaani_audio_bridge &&
cp /data/local/tmp/.uplink_play_build.sh /data/adb/ksu/bin/uplink_play.sh &&
chmod 0755 /data/adb/ksu/bin/uplink_play /data/adb/ksu/bin/vaani_audio_bridge /data/adb/ksu/bin/uplink_play.sh &&
rm -f /data/local/tmp/.uplink_play_build.c /data/local/tmp/.vaani_bridge_build.c /data/local/tmp/.vaani_xt_audio_build.c /data/local/tmp/realme_xt_audio.h /data/local/tmp/.uplink_play_build.sh
"'

echo "[3/3] Installed:"
adb "${ADB_ARGS[@]}" shell 'su -c "ls -la /data/adb/ksu/bin/uplink_play /data/adb/ksu/bin/vaani_audio_bridge /data/adb/ksu/bin/uplink_play.sh"'
