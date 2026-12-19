#!/system/bin/sh
# Mimi service.sh — late_start service, runs as root.
# Starts rootd in the background once the module is loaded.
MODDIR="${0%/*}"

chmod 0755 "$MODDIR/rootd" "$MODDIR/su" 2>/dev/null
chmod 0644 "$MODDIR/allowlist.so" "$MODDIR/deny.so" 2>/dev/null

[ -f "$MODDIR/mode" ] || printf 'deny\n' > "$MODDIR/mode"
[ -f "$MODDIR/allowlist.conf" ] || : > "$MODDIR/allowlist.conf"
chmod 0600 "$MODDIR/mode" "$MODDIR/allowlist.conf" 2>/dev/null

"$MODDIR/rootd" >/dev/null 2>&1 &
