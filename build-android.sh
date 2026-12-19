#!/bin/sh
# Cross-compile Mimi for arm64 Android from a non-NDK Linux host.
#
# Requirements:
#   - Android NDK (r27c or any r2x with clang-18) unpacked somewhere.
#   - On an arm64 host, qemu-x86_64-static plus amd64 libs, because the
#     NDK prebuilt toolchain is x86_64.
# Usage:
#   NDK=/path/to/android-ndk-r27c sh build-android.sh
set -e
case "$0" in */*) cd "${0%/*}" ;; esac

NDK="${NDK:?set NDK to the android-ndk directory}"
API="${API:-30}"
CC_ELF="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/clang-18"
LLD_ELF="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/ld.lld"
SYSROOT="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot"
LIBDIR="$SYSROOT/usr/lib/aarch64-linux-android/$API"
TMPL="aarch64-linux-android$API"

# On an arm64 host the x86_64 NDK binaries need qemu-x86_64-static.
EMU=""
if [ "$(uname -m)" != "x86_64" ] && command -v qemu-x86_64-static >/dev/null 2>&1; then
    EMU="qemu-x86_64-static"
fi

run_cc() { $EMU "$CC_ELF" --target="$TMPL" "$@"; }
run_ld() { $EMU "$LLD_ELF" "$@"; }

mkdir -p build-android
CFLAGS="-O2 -Wall -Wextra -std=c11"

run_cc $CFLAGS -fPIE -c -o build-android/rootd.o rootd.c
run_cc $CFLAGS -fPIE -c -o build-android/su.o su.c
run_cc $CFLAGS -fPIC -c -o build-android/allowlist.o allowlist.c
run_cc $CFLAGS -fPIC -c -o build-android/deny.o deny.c

run_ld -pie -dynamic-linker /system/bin/linker64 --sysroot="$SYSROOT" \
    -o build-android/rootd \
    "$LIBDIR/crt_pad_segment.o" "$LIBDIR/crtbegin_dynamic.o" build-android/rootd.o \
    -L"$LIBDIR" -lc -ldl -lm "$LIBDIR/crtend_android.o"

run_ld -pie -dynamic-linker /system/bin/linker64 --sysroot="$SYSROOT" \
    -o build-android/su \
    "$LIBDIR/crt_pad_segment.o" "$LIBDIR/crtbegin_dynamic.o" build-android/su.o \
    -L"$LIBDIR" -lc -lm "$LIBDIR/crtend_android.o"

run_ld -shared --sysroot="$SYSROOT" -o build-android/allowlist.so \
    "$LIBDIR/crtbegin_so.o" build-android/allowlist.o \
    -L"$LIBDIR" -lc "$LIBDIR/crtend_so.o"

run_ld -shared --sysroot="$SYSROOT" -o build-android/deny.so \
    "$LIBDIR/crtbegin_so.o" build-android/deny.o \
    -L"$LIBDIR" -lc "$LIBDIR/crtend_so.o"

echo "android binaries in build-android/"
