#!/system/bin/sh
# 打包 Mimi 救砖模块（mimi-safe-mode）和卸载模块（mimi-uninstaller）。
# 两个模块都是纯 shell，不需要编译，直接打包成可刷入 zip。
# 用法（在仓库根目录）：sh package-extras.sh
set -e
case "$0" in */*) cd "${0%/*}" ;; esac

OUT_DIR=dist
META=META-INF

pack_module() {
    name="$1"
    src_dir="$2"
    out="$OUT_DIR/$name.zip"
    stage="$OUT_DIR/stage-$name"

    [ -d "$src_dir" ] || { echo "missing $src_dir" >&2; exit 1; }

    rm -rf "$stage" "$out"
    mkdir -p "$stage"

    # 模块内容放在 zip 根目录
    cp -r "$src_dir"/. "$stage"/
    # 保留 Magisk 的安装入口，方便同一 zip 用 Magisk 安装
    cp -r "$META" "$stage"/META-INF

    chmod 0755 "$stage"/*.sh
    chmod 0644 "$stage/module.prop" \
               "$stage/META-INF/com/google/android/update-binary" \
               "$stage/META-INF/com/google/android/updater-script"

    ( cd "$stage" && zip -qr "../$(basename "$out")" . )
    rm -rf "$stage"
    echo "$out"
}

mkdir -p "$OUT_DIR"
pack_module mimi-safe-mode mimi-safe-mode
pack_module mimi-uninstaller mimi-uninstaller
