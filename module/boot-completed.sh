#!/system/bin/sh
# 开机完成后再兜底启动一次 supervisor（Magisk/KernelSU 支持时）
MODDIR=${0%/*}
STATE=/data/adb/plf110_dualaudio
SELF="$STATE/supervisor.pid"
mkdir -p "$STATE" 2>/dev/null
if [ -f "$SELF" ]; then
  p="$(cat "$SELF" 2>/dev/null)"
  [ -n "$p" ] && kill -0 "$p" 2>/dev/null && exit 0
fi
if command -v setsid >/dev/null 2>&1; then
  setsid sh "$MODDIR/bin/supervise.sh" >/dev/null 2>&1 &
else
  nohup sh "$MODDIR/bin/supervise.sh" >/dev/null 2>&1 &
fi
echo "$(date '+%m-%d %H:%M:%S') boot-completed start supervisor" >> "$STATE/service.log" 2>/dev/null
exit 0
