#!/system/bin/sh
MODDIR=${0%/*}
STATE=/data/adb/plf110_dualaudio
for f in "$STATE/supervisor.pid" "$STATE/duad.pid"; do
  [ -f "$f" ] || continue
  p="$(cat "$f" 2>/dev/null)"
  [ -n "$p" ] || continue
  cmd="$(tr '\0' ' ' < "/proc/$p/cmdline" 2>/dev/null)"
  case "$cmd" in
    *plf110_dualaudio*) kill "$p" 2>/dev/null ;;
  esac
done
sleep 1
sh "$MODDIR/bin/dualaudio" restore >/dev/null 2>&1
rm -rf "$STATE" 2>/dev/null
