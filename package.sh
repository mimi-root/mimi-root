#!/system/bin/sh
# Build a flashable KernelSU/Magisk module zip from mimi/.
# Binaries must already be built (run build.sh first). Run from project root.
set -e
case "$0" in */*) cd "${0%/*}" ;; esac

MODDIR=mimi
OUT="$(pwd)/dist/mimi-v0.2-beta.zip"
STAGE=dist/stage
mkdir -p dist
rm -rf "$STAGE" "$OUT"
mkdir -p "$STAGE"

for f in rootd su allowlist.so deny.so; do
    [ -f "$MODDIR/$f" ] || { echo "missing $MODDIR/$f (run build.sh)" >&2; exit 1; }
done

cp -r "$MODDIR"/. "$STAGE"/
cp -r META-INF "$STAGE"/META-INF

chmod 0755 "$STAGE/rootd" "$STAGE/su" "$STAGE/service.sh" \
           "$STAGE/rootctl.sh" "$STAGE/customize.sh" "$STAGE/avc-rules.sh" \
           "$STAGE/META-INF/com/google/android/update-binary"
chmod 0644 "$STAGE"/*.so "$STAGE/module.prop" "$STAGE/rootd.rc" "$STAGE/sepolicy.rule" \
           "$STAGE/META-INF/com/google/android/updater-script"
chmod 0600 "$STAGE/mode" "$STAGE/allowlist.conf"

( cd "$STAGE" && zip -qr "$OUT" . )
rm -rf "$STAGE"
echo "$OUT"
