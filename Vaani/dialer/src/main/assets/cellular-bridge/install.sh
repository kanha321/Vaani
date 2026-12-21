#!/system/bin/sh
set -eu

[ "$(id -u)" = 0 ] || exit 10
case "$(getprop ro.board.platform)" in
    taro) [ -r /vendor/lib64/libpalclient.so ] || exit 11 ;;
    sdm710)
        [ "$(getprop ro.product.device)" = RMX1921 ] &&
            [ -r /system/lib64/libtinyalsa.so ] || exit 11
        ;;
    *) exit 11 ;;
esac

target=$1
digest=$2
umask 077
mkdir -p "${target%/*}" || exit 13
candidate=$(mktemp "$target.XXXXXX") || exit 13
trap 'rm -f "$candidate"' EXIT
trap 'exit 13' HUP INT TERM

cat > "$candidate" || exit 13
actual=$(sha256sum "$candidate") || exit 13
[ "${actual%% *}" = "$digest" ] || exit 13
chmod 0755 "$candidate" || exit 13
"$candidate" --check >/dev/null 2>&1 || exit 12
mv -fT "$candidate" "$target" || exit 13
