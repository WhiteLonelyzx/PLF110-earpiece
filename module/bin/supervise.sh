#!/system/bin/sh
# PLF110 听筒增强 · 守护的守护（防 LMK / 进程组被杀）
MODDIR=${0%/*}
MODDIR=${MODDIR%/bin}
STATE=/data/adb/plf110_dualaudio
PIDF="$STATE/duad.pid"
SELF="$STATE/supervisor.pid"
LOG="$STATE/supervisor.log"
mkdir -p "$STATE" 2>/dev/null
LOCK="$STATE/supervisor.lock"
if ! mkdir "$LOCK" 2>/dev/null; then
  sleep 1
  p="$(cat "$LOCK/pid" 2>/dev/null)"
  if [ -z "$p" ]; then
    echo "$(date '+%m-%d %H:%M:%S') another supervisor (starting) -> exit" >> "$LOG" 2>/dev/null
    exit 0
  fi
  if kill -0 "$p" 2>/dev/null; then
    cmd="$(tr '\0' ' ' < "/proc/$p/cmdline" 2>/dev/null)"
    case "$cmd" in
      *supervise.sh*) echo "$(date '+%m-%d %H:%M:%S') another supervisor (pid=$p) -> exit" >> "$LOG" 2>/dev/null; exit 0 ;;
    esac
  fi
  rm -rf "$LOCK" 2>/dev/null
  mkdir "$LOCK" 2>/dev/null || exit 0
fi
echo $$ > "$LOCK/pid" 2>/dev/null
echo -1000 > /proc/$$/oom_score_adj 2>/dev/null
echo $$ > "$SELF" 2>/dev/null
trap 'rm -rf "$LOCK" 2>/dev/null' EXIT INT TERM HUP
log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG" 2>/dev/null; }
if [ -f "$LOG" ]; then
  sz=$(wc -c < "$LOG" 2>/dev/null)
  [ "${sz:-0}" -gt 131072 ] && tail -c 65536 "$LOG" > "$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG"
fi
log "supervisor start pid=$$"

start_daemon() {
  if command -v setsid >/dev/null 2>&1; then
    setsid sh "$MODDIR/bin/duad.sh" >/dev/null 2>&1 &
  else
    nohup sh "$MODDIR/bin/duad.sh" >/dev/null 2>&1 &
  fi
}

t=0
while :; do
  if [ -f "$MODDIR/disable" ]; then
    log "module disabled -> supervisor exit"
    exit 0
  fi
  if [ -f "$STATE/unsupported" ]; then
    log "daemon reported unsupported -> supervisor exit"
    exit 1
  fi
  if [ -f "$PIDF" ]; then
    p="$(cat "$PIDF" 2>/dev/null)"
    if [ -n "$p" ] && kill -0 "$p" 2>/dev/null; then
      sleep 20
      t=$((t+20))
      [ $((t % 300)) -lt 20 ] && log "heartbeat supervisor pid=$$ daemon=$p"
      continue
    fi
  fi
  log "daemon missing -> restart"
  start_daemon
  sleep 10
done
