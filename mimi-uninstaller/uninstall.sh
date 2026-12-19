#!/system/bin/sh
# Mimi 卸载模块：彻底清理 mimi 主模块及所有已知运行时残留。
#
# 清理范围：
#   - 主模块目录 /data/adb/modules/mimi
#   - 待更新目录 /data/adb/modules_update/mimi
#   - 正在运行的 rootd 进程（含 fork 的 worker）
#   - /dev/socket/rootd.sock 和 /dev/socket/rootd.sock.lock
#   - 旧版本曾复制到 /data/local/tmp 的 su 副本
#
# 所有操作都是幂等的，可以重复执行。

MIMI_DIR=/data/adb/modules/mimi

# 只停止可执行文件位于主模块目录下的 rootd，避免误杀其他同名进程。
# 依次检查 /proc/<pid>/exe 与 /proc/<pid>/cmdline，防止某环境下 exe 读取受限。
stop_rootd() {
    pids=""
    for p in /proc/[0-9]*; do
        pid=${p#/proc/}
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

# 1. 先停进程，再删除目录和 socket，避免进程继续往已删除路径写东西。
stop_rootd

# 2. 删除主模块和可能存在的更新暂存目录。
rm -rf /data/adb/modules/mimi
rm -rf /data/adb/modules_update/mimi

# 3. 清理 socket 与锁文件。
rm -f /dev/socket/rootd.sock
rm -f /dev/socket/rootd.sock.lock

# 4. 清理旧版本留在 /data/local/tmp 的 su 副本。
rm -f /data/local/tmp/mimi-su
rm -f /data/local/tmp/own-root-su

# 5. 尽量让删除落盘。
sync 2>/dev/null

exit 0
