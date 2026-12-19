#!/system/bin/sh
# 刷入 mimi-uninstaller 并重启后，在 late_start 阶段执行一次清理。
# 清理完成后给自己写 remove 标记，下次开机时由 KernelSU/Magisk 移除本模块。
# 如果用户在管理器里直接卸载本模块，uninstall.sh 也会被调用，逻辑幂等。

MODDIR="${0%/*}"

# 执行清理逻辑（同目录的 uninstall.sh）。
if [ -f "$MODDIR/uninstall.sh" ]; then
    sh "$MODDIR/uninstall.sh"
fi

# 标记本模块在下次开机时被管理器删除。
touch "$MODDIR/remove"
