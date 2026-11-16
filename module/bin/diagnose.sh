#!/system/bin/sh
# 一键诊断：把 ColorOS 15/17 的音频现场收集到一个文件
MODDIR=${0%/*}
MODDIR=${MODDIR%/bin}
K="$MODDIR/bin/kctl"
STATE=/data/adb/plf110_dualaudio
OUT=/sdcard/PLF110-听筒增强诊断.txt
: > "$OUT" 2>/dev/null

{
  echo "===== PLF110 听筒增强诊断 ====="
  date
  echo "model=$(getprop ro.product.model) device=$(getprop ro.product.device)"
  echo "os=$(getprop ro.build.version.release) sdk=$(getprop ro.build.version.sdk) kernel=$(uname -r)"
  echo
  echo "--- settings ---"
  for k in plf110_dua_mode plf110_dua_level plf110_dua_follow plf110_dua_ratio; do
    echo "$k=$(settings get global "$k" 2>/dev/null)"
  done
  echo
  echo "--- status ---"
  cat "$STATE/status" 2>/dev/null
  echo
  echo "--- processes ---"
  found=0
  for d in /proc/[0-9]*; do
    c="$(tr '\0' ' ' < "$d/cmdline" 2>/dev/null)"
    case "$c" in
      *plf110_dualaudio/bin/duad.sh*|*plf110_dualaudio/bin/supervise.sh*)
        echo "${d#/proc/} $c"
        found=1
        ;;
    esac
  done
  [ "$found" = 0 ] && echo "(none)"
  echo
  echo "--- logs ---"
  echo "[duad.log]"; tail -60 "$STATE/duad.log" 2>/dev/null
  echo "[supervisor.log]"; tail -30 "$STATE/supervisor.log" 2>/dev/null
  echo "[service.log]"; tail -30 "$STATE/service.log" 2>/dev/null
  echo
  echo "--- probe ---"
  POL="$(dumpsys media.audio_policy 2>/dev/null | grep -E 'Phone state:|Num Active Tracks:' | head -4)"
  printf '%s\n' "$POL"
  echo "STREAM_MUSIC:"
  dumpsys audio 2>/dev/null | grep -A20 'STREAM_MUSIC' | grep -m1 'Devices:'
  echo "started players:"
  dumpsys audio 2>/dev/null | grep -E 'deviceIds:.*state:started' | head -10
  echo "flinger:"
  dumpsys media.audio_flinger 2>/dev/null | grep -E 'Output thread|Standby:' | head -30
  echo
  echo "--- mixer ---"
  for c in "ADDA_DL_CH1 DL_24CH_CH1" "ADDA_DL_CH2 DL_24CH_CH2" "ADDA_DL_CH3 DL_24CH_CH1" "ADDA_DL_CH4 DL_24CH_CH2" "RCV Mux" "Handset Volume" "I2SOUT4_CH1 DL_24CH_CH1" "I2SOUT4_CH2 DL_24CH_CH2"; do
    echo "$c = $("$K" get "$c" 2>/dev/null)"
  done
} >> "$OUT" 2>&1

chmod 644 "$OUT" 2>/dev/null
echo "$OUT"
