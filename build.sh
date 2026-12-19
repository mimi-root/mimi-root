#!/system/bin/sh
# Build Mimi on Termux/Android (clang, NDK or Termux gcc). Run `sh build.sh`.
set -e
case "$0" in */*) cd "${0%/*}" ;; esac

CC="${CC:-}"
if [ -z "$CC" ]; then
    for c in cc clang aarch64-linux-android-clang armv7a-linux-androideabi-clang gcc; do
        if command -v "$c" >/dev/null 2>&1; then CC="$c"; break; fi
    done
fi
if [ -z "$CC" ]; then
    echo "no C compiler found (pkg install clang)" >&2
    exit 1
fi

MODDIR=mimi
CFLAGS="${CFLAGS:--O2 -Wall -Wextra -std=c11}"

mkdir -p "$MODDIR" dist

"$CC" $CFLAGS -fPIE -pie -o "$MODDIR/rootd" rootd.c -ldl
"$CC" $CFLAGS -fPIE -pie -o "$MODDIR/su" su.c
"$CC" $CFLAGS -fPIC -shared -o "$MODDIR/allowlist.so" allowlist.c
"$CC" $CFLAGS -fPIC -shared -o "$MODDIR/deny.so" deny.c

echo "built into $MODDIR/"

# Pack flashable module zip if zip exists (package.sh stages META-INF too).
if command -v zip >/dev/null 2>&1; then
    sh package.sh
else
    echo "zip not installed, skipping packaging (pkg install zip)"
fi
