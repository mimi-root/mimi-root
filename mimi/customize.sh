#!/system/bin/sh
# Flash-time setup. Keeps existing mode/allowlist.conf on module update.
MODPATH="${MODPATH:-${0%/*}}"

chmod 0755 "$MODPATH/rootd" "$MODPATH/su" 2>/dev/null
chmod 0644 "$MODPATH/allowlist.so" "$MODPATH/deny.so" 2>/dev/null
chmod 0755 "$MODPATH/service.sh" "$MODPATH/rootctl.sh" "$MODPATH/avc-rules.sh" 2>/dev/null
chmod 0644 "$MODPATH/module.prop" "$MODPATH/rootd.rc" "$MODPATH/sepolicy.rule" 2>/dev/null

[ -f "$MODPATH/mode" ] || printf 'deny\n' > "$MODPATH/mode"
[ -f "$MODPATH/allowlist.conf" ] || : > "$MODPATH/allowlist.conf"
chmod 0600 "$MODPATH/mode" "$MODPATH/allowlist.conf" 2>/dev/null
