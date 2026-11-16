#!/system/bin/sh
# PLF110 听筒增强 · late_start service
MODDIR=${0%/*}
STATE=/data/adb/plf110_dualaudio
LOG="$STATE/service.log"
mkdir -p "$STATE" 2>/dev/null
chmod 755 "$MODDIR/bin/kctl" "$MODDIR/bin/duad.sh" "$MODDIR/bin/dualaudio" "$MODDIR/bin/supervise.sh" 2>/dev/null
log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG" 2>/dev/null; }

i=0
while [ "$i" -lt 60 ]; do
  [ "$(getprop sys.boot_completed)" = 1 ] && break
  sleep 2
  i=$((i+1))
done
log "boot_completed after ${i}x2s"

# 给设置页/桌面 App 授予写 Settings.Global 的权限
if pm path com.plf110.dualaudio >/dev/null 2>&1; then
  pm grant com.plf110.dualaudio android.permission.WRITE_SECURE_SETTINGS >/dev/null 2>&1
  log "granted WRITE_SECURE_SETTINGS"
fi

# 启动 supervisor（自己会 setsid 守护 daemon）
if command -v setsid >/dev/null 2>&1; then
  setsid sh "$MODDIR/bin/supervise.sh" >/dev/null 2>&1 &
else
  nohup sh "$MODDIR/bin/supervise.sh" >/dev/null 2>&1 &
fi
log "supervisor start requested"

# 90 秒后标记本次开机成功（供 post-fs-data 判断 panic/watchdog）
( sleep 90; touch "$STATE/boot_ok" 2>/dev/null; log "boot_ok" ) &
exit 0
