#!/system/bin/sh
# 刷入时设置文件权限（KernelSU 会 source 本脚本）。
MODPATH="${MODPATH:-${0%/*}}"

chmod 0755 "$MODPATH/service.sh" "$MODPATH/uninstall.sh" 2>/dev/null
chmod 0644 "$MODPATH/module.prop" "$MODPATH/customize.sh" 2>/dev/null
