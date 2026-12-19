#!/system/bin/sh
# Mimi 救砖模块：在 late_start 阶段执行。
# 作用：
#   1. 立即停止正在运行的 rootd（连同它的 fork worker）；
#   2. 给主模块 mimi 写入 disable 标记，下一次开机时 KernelSU/Magisk 不再加载它；
#   3. 清理本次开机残留的 rootd socket。
# 说明：disable 标记要到下次开机才生效，所以这里额外停止 rootd。
# 本脚本是 POSIX sh，严格只用常见命令。

MIMI_DIR=/data/adb/modules/mimi

# 只停止可执行文件位于主模块目录下的 rootd，避免误杀其他同名进程。
# 依次检查 /proc/<pid>/exe 与 /proc/<pid>/cmdline，防止某环境下 exe 读取受限。
stop_rootd() {
    pids=""
    for p in /proc/[0-9]*; do
        pid=${p#/proc/}
        # 跳过当前脚本自己的 shell
        [ "$pid" = "$$" ] && continue
        matched=0
        if [ -r "$p/exe" ]; then
            exe=$(readlink "$p/exe" 2>/dev/null)
            case "$exe" in
                "$MIMI_DIR/rootd"|"$MIMI_DIR/rootd (deleted)") matched=1 ;;
            esac
        fi
        if [ "$matched" = 0 ] && [ -r "$p/cmdline" ]; then
            argv0=$(tr '\0' '\n' < "$p/cmdline" 2>/dev/null | head -n 1)
            case "$argv0" in
                "$MIMI_DIR/rootd") matched=1 ;;
            esac
        fi
        if [ "$matched" = 1 ]; then
            pids="$pids $pid"
        fi
    done

    if [ -n "$pids" ]; then
        kill $pids 2>/dev/null
        sleep 1
        kill -9 $pids 2>/dev/null
    fi
}

stop_rootd

# 只有主模块目录确实存在时才写 disable，避免卸载后又被重新创建出空目录。
if [ -d "$MIMI_DIR" ]; then
    touch "$MIMI_DIR/disable"
    chmod 0644 "$MIMI_DIR/disable" 2>/dev/null
    rm -f /dev/socket/rootd.sock /dev/socket/rootd.sock.lock
fi
