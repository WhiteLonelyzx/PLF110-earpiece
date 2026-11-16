#!/system/bin/sh
# PLF110 听筒增强 · post-fs-data
# 只做安全检查，不碰音频（此时 audio HAL 还没起来）。
MODDIR=${0%/*}
STATE=/data/adb/plf110_dualaudio
mkdir -p "$STATE" 2>/dev/null
chmod 755 "$MODDIR/bin/kctl" 2>/dev/null
LOG="$STATE/safety.log"
log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG" 2>/dev/null; }

REASON="$(getprop sys.boot.reason)$(getprop ro.boot.bootreason)"
case "$REASON" in
  *panic*|*watchdog*|*hard_reset*|*oops*)
    if [ ! -f "$STATE/boot_ok" ]; then
      : > "$MODDIR/disable"
      log "previous boot reason='$REASON' and boot_ok missing -> disabled"
      exit 0
    fi
    ;;
esac

# 版本升级时清掉旧的禁用/失败标记（重装即重试）
VER="$(sed -n 's/^versionCode=//p' "$MODDIR/module.prop" 2>/dev/null)"
if [ -n "$VER" ] && [ "$VER" != "$(cat "$STATE/version" 2>/dev/null)" ]; then
  echo "$VER" > "$STATE/version" 2>/dev/null
  rm -f "$STATE/boot_ok" "$STATE/audio_fail" "$STATE/unsupported" 2>/dev/null
  log "versionCode $VER installed"
fi
exit 0
