#!/system/bin/sh
# Configure Mimi. Run as root:
#   sh /data/adb/modules/mimi/rootctl.sh status
#   sh .../rootctl.sh deny
#   sh .../rootctl.sh allow bin.mt.plus
#   sh .../rootctl.sh remove bin.mt.plus
#   sh .../rootctl.sh list
set -e
MODDIR="${0%/*}"
MODE="$MODDIR/mode"
ALLOW="$MODDIR/allowlist.conf"

[ -f "$MODE" ] || printf 'deny\n' > "$MODE"
[ -f "$ALLOW" ] || : > "$ALLOW"

valid_pkg() {
    case "$1" in
        ''|*[!A-Za-z0-9_.]*) return 1 ;;
    esac
    return 0
}

case "${1:-status}" in
status)
    echo "mode: $(cat "$MODE")"
    echo "allowlist:"
    cat "$ALLOW"
    ;;
deny)
    printf 'deny\n' > "$MODE"
    echo "mode: deny"
    ;;
allowlist)
    printf 'allowlist\n' > "$MODE"
    echo "mode: allowlist"
    ;;
allow)
    pkg="${2:-}"
    valid_pkg "$pkg" || { echo "invalid package name: $pkg" >&2; exit 2; }
    grep -qxF "$pkg" "$ALLOW" || echo "$pkg" >> "$ALLOW"
    printf 'allowlist\n' > "$MODE"
    echo "allowed: $pkg (mode: allowlist)"
    ;;
remove)
    pkg="${2:-}"
    valid_pkg "$pkg" || { echo "invalid package name: $pkg" >&2; exit 2; }
    grep -vxF "$pkg" "$ALLOW" > "$ALLOW.tmp" || true
    mv "$ALLOW.tmp" "$ALLOW"
    echo "removed: $pkg"
    ;;
list)
    cat "$ALLOW"
    ;;
*)
    echo "usage: $0 status|deny|allowlist|allow <pkg>|remove <pkg>|list" >&2
    exit 2
    ;;
esac
