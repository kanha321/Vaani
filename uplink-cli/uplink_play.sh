#!/system/bin/sh
# Wrapper for /data/local/bin/uplink_play.
# Supports WAV, raw PCM, built-in --tone, or any compressed format (MP3/M4A/OGG/FLAC/etc.)
# decoded on the fly via Termux ffmpeg into 48 kHz mono S16_LE PCM.

BIN="${UPLINK_PLAY_BIN:-/data/adb/ksu/bin/uplink_play}"
FFMPEG="${FFMPEG_BIN:-/data/data/com.termux/files/usr/bin/ffmpeg}"

if [ "$#" -eq 0 ] || [ "$1" = "-h" ] || [ "$1" = "--help" ]; then
    echo "Usage:"
    echo "  uplink_play.sh [--volume 0.8] <audio_file_or_wav>"
    echo "  uplink_play.sh --tone 1000 [--duration 3] [--volume 0.8]"
    echo ""
    echo "Direct options passed to native binary for .wav / --raw / --tone / '-'."
    echo "Other extensions (.mp3/.m4a/.ogg/.opus/.flac/etc.) are decoded via ffmpeg."
    exit 0
fi

VOL="1.0"
PASSTHROUGH=0
LAST_ARG=""
PASS_ARGS=""

while [ "$#" -gt 0 ]; do
    case "$1" in
        --tone|--raw|-)
            PASSTHROUGH=1
            PASS_ARGS="$PASS_ARGS '$1'"
            shift
            ;;
        -v|--volume)
            VOL="$2"
            PASS_ARGS="$PASS_ARGS '$1' '$2'"
            shift 2
            ;;
        -h|--help|-r|--rate|-c|--channels|-l|--loop|-d|--duration|--chunk-ms|-q|--quiet)
            PASS_ARGS="$PASS_ARGS '$1'"
            if [ "$1" != "-q" ] && [ "$1" != "--quiet" ] && [ "$#" -ge 2 ]; then
                PASS_ARGS="$PASS_ARGS '$2'"
                shift 2
                continue
            fi
            shift
            ;;
        *)
            LAST_ARG="$1"
            PASS_ARGS="$PASS_ARGS '$1'"
            shift
            ;;
    esac
done

run_as_root() {
    if [ "$(id -u)" -eq 0 ]; then
        eval "$*"
    else
        su -c "$*"
    fi
}

if [ "$PASSTHROUGH" -eq 1 ] || [ -z "$LAST_ARG" ]; then
    run_as_root "$BIN $PASS_ARGS"
    exit $?
fi

case "$LAST_ARG" in
    *.wav|*.WAV|*.pcm|*.PCM)
        run_as_root "$BIN $PASS_ARGS"
        exit $?
        ;;
esac

if [ -x "$FFMPEG" ] || command -v ffmpeg >/dev/null 2>&1; then
    FF_CMD="$FFMPEG"
    [ ! -x "$FF_CMD" ] && FF_CMD="ffmpeg"
    "$FF_CMD" -v error -i "$LAST_ARG" -f s16le -ac 1 -ar 48000 - | \
        run_as_root "$BIN --raw -r 48000 -c 1 -v '$VOL' -"
    exit $?
elif [ "$(id -u)" -ne 0 ]; then
    # Running from adb shell (cannot execute Termux binary directly); try via su.
    run_as_root "'$FFMPEG' -v error -i '$LAST_ARG' -f s16le -ac 1 -ar 48000 - | '$BIN' --raw -r 48000 -c 1 -v '$VOL' -"
    exit $?
else
    echo "ffmpeg not found; trying native binary directly (requires 16-bit WAV)." >&2
    run_as_root "$BIN $PASS_ARGS"
    exit $?
fi
