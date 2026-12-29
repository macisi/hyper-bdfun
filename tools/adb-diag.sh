#!/usr/bin/env bash
set -euo pipefail

PKG="com.macisi.hyperbdfun.debug"
SERIAL=""

usage() {
    cat <<'EOF'
用法: bash tools/adb-diag.sh [-s <serial>] [-p <package>] <命令> [参数]

只读真机诊断（不修改设备状态）:
  hdr                 检查设备 HDR 能力、省电拦截与当前应用窗口 colorMode/format
  media               检查 MediaSession 封面/元数据/播放状态与通知摘要
  logs [行数]         读取应用日志并脱敏敏感凭据（默认 120 行）
  freeze              读取主线程卡顿日志 files/freeze.log
  screenshot [输出路径] 拉取手机最新截图，或在未传路径时保存到 /tmp/bdfun-shot.png
  -h, --help          显示帮助

选项:
  -s <serial>   指定 adb 设备序列号（默认自动选择唯一在线设备）
  -p <package>  指定应用包名（默认 com.macisi.hyperbdfun.debug）
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        -s)
            SERIAL="${2:-}"
            shift 2
            ;;
        -p)
            PKG="${2:-}"
            shift 2
            ;;
        -h|--help)
            usage
            exit 0
            ;;
        --)
            shift
            break
            ;;
        -*)
            echo "未知选项: $1" >&2
            usage >&2
            exit 2
            ;;
        *)
            break
            ;;
    esac
done

CMD="${1:-}"
if [[ -z "$CMD" ]]; then
    usage
    exit 0
fi
shift || true

resolve_serial() {
    if [[ -n "$SERIAL" ]]; then
        printf '%s\n' "$SERIAL"
        return 0
    fi
    local devices
    devices="$(adb devices | awk 'NR>1 && $2=="device" {print $1}')"
    local count
    count="$(printf '%s\n' "$devices" | sed '/^$/d' | wc -l | tr -d ' ')"
    if [[ "$count" -eq 0 ]]; then
        echo "未检测到在线 adb 设备。" >&2
        exit 1
    elif [[ "$count" -gt 1 ]]; then
        echo "检测到多个设备，请用 -s <serial> 指定：" >&2
        printf '%s\n' "$devices" >&2
        exit 1
    fi
    printf '%s\n' "$devices"
}

ADB_SERIAL="$(resolve_serial)"
ADB=(adb -s "$ADB_SERIAL")

redact_stream() {
    python3 - <<'PY'
import re, sys
text = sys.stdin.read()
patterns = [
    (re.compile(r'(?i)\b(SESSDATA|bili_jct|DedeUserID|access_key|access_token|refresh_token|cookie|sign|authorization)\s*[=:]\s*([^\s&;,]+)'), r'\1=[REDACTED]'),
    (re.compile(r'(https?://[^\s?\'"<>]+)\?[^\s\'"<>]+'), r'\1?[REDACTED]'),
]
for pat, repl in patterns:
    text = pat.sub(repl, text)
sys.stdout.write(text)
PY
}

case "$CMD" in
    hdr)
        echo "=== 设备与 Display HDR 状态 ($ADB_SERIAL) ==="
        "${ADB[@]}" shell getprop ro.product.model
        "${ADB[@]}" shell dumpsys display | grep -E "mSupportedHdrTypes|mMaxLuminance|highestHdrSdrRatio|allowInLowPowerMode|isForceSdr|userDisabledHdrTypes|mColorMode" | head -n 30 || true
        echo "=== 硬件视频解码器 ==="
        "${ADB[@]}" shell dumpsys media.player | grep -E "c2\..*(hevc|av1|dolby)" | head -n 20 || true
        echo "=== 活动窗口 colorMode / Format ($PKG) ==="
        "${ADB[@]}" shell dumpsys window windows | grep -E -A 6 "Window\{.*$PKG" | grep -E "Window\{|mAttrs=|format=|colorMode=" | head -n 24 || true
        ;;
    media)
        echo "=== MediaSession ($PKG) ==="
        "${ADB[@]}" shell dumpsys media_session | awk -v pkg="$PKG" '
            /Sessions Stack|MediaSessionRecord/ { show = ($0 ~ pkg) }
            show { print }
            /^$/ && show { show = 0; print "" }
        ' | head -n 80 || true
        echo "=== 通知栏媒体状态 ($PKG) ==="
        "${ADB[@]}" shell dumpsys notification --noredact | grep -E -B 1 -A 8 "pkg=$PKG" | head -n 40 || true
        ;;
    logs)
        LINES="${1:-120}"
        "${ADB[@]}" shell run-as "$PKG" tail -n "$LINES" files/bdFun-logs/current.log 2>/dev/null | redact_stream || {
            echo "未找到 $PKG 的调试日志（确认已安装 debug 包且产生过日志）。" >&2
            exit 1
        }
        ;;
    freeze)
        "${ADB[@]}" shell run-as "$PKG" cat files/freeze.log 2>/dev/null | redact_stream || {
            echo "未找到 $PKG 的 freeze.log。"
        }
        ;;
    screenshot)
        OUT="${1:-/tmp/bdfun-shot.png}"
        LATEST="$("${ADB[@]}" shell "ls -t /sdcard/Pictures/Screenshots/* 2>/dev/null | head -n 1" | tr -d '\r')"
        if [[ -n "$LATEST" ]]; then
            echo "拉取最新系统截图: $LATEST -> $OUT"
            "${ADB[@]}" pull "$LATEST" "$OUT"
        else
            echo "相册无截图，直接抓取当前屏幕 -> $OUT"
            "${ADB[@]}" exec-out screencap -p > "$OUT"
        fi
        ;;
    *)
        echo "未知命令: $CMD" >&2
        usage >&2
        exit 2
        ;;
esac
