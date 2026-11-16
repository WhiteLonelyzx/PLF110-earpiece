#!/system/bin/sh
# PLF110 听筒增强 · 后台守护
# 只在“媒体正在从扬声器播放”时把扬声器数据流镜像到听筒；停止/来电/关闭时恢复。
MODDIR=${0%/*}
MODDIR=${MODDIR%/bin}
K="$MODDIR/bin/kctl"
STATE=/data/adb/plf110_dualaudio
LOG="$STATE/duad.log"
PIDF="$STATE/duad.pid"
MODE_KEY=plf110_dua_mode
LEVEL_KEY=plf110_dua_level
FOLLOW_KEY=plf110_dua_follow
RATIO_KEY=plf110_dua_ratio

mkdir -p "$STATE" 2>/dev/null
DLOCK="$STATE/daemon.lock"
if ! mkdir "$DLOCK" 2>/dev/null; then
  sleep 1
  dp="$(cat "$DLOCK/pid" 2>/dev/null)"
  if [ -z "$dp" ]; then
    echo "$(date '+%m-%d %H:%M:%S') another daemon (starting) -> exit" >> "$LOG" 2>/dev/null
    exit 0
  fi
  if kill -0 "$dp" 2>/dev/null; then
    cmd="$(tr '\0' ' ' < "/proc/$dp/cmdline" 2>/dev/null)"
    case "$cmd" in
      *duad.sh*) echo "$(date '+%m-%d %H:%M:%S') another daemon (pid=$dp) -> exit" >> "$LOG" 2>/dev/null; exit 0 ;;
    esac
  fi
  rm -rf "$DLOCK" 2>/dev/null
  mkdir "$DLOCK" 2>/dev/null || exit 0
fi
echo $$ > "$DLOCK/pid" 2>/dev/null
echo -1000 > /proc/$$/oom_score_adj 2>/dev/null
log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG" 2>/dev/null; }
if [ -f "$LOG" ]; then
  sz=$(wc -c < "$LOG" 2>/dev/null)
  [ "${sz:-0}" -gt 262144 ] && tail -c 131072 "$LOG" > "$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG"
fi

geti() { v="$(settings get global "$1" 2>/dev/null)"; case "$v" in ''|null) echo "$2" ;; *) echo "$v" ;; esac; }
kget() { "$K" get "$1" 2>/dev/null | sed -n 's/^[^=]*= //p'; }
kset() { "$K" set "$1" "$2" >/dev/null 2>&1; }

check_supported() {
  for c in "ADDA_DL_CH1 DL_24CH_CH1" "RCV Mux" "Handset Volume" "I2SOUT4_CH1 DL_24CH_CH1"; do
    v="$(kget "$c")"
    if [ -z "$v" ]; then
      log "unsupported: control '$c' not found"
      return 1
    fi
  done
  return 0
}

restore() {
  kset "ADDA_DL_CH1 DL_24CH_CH1" 0
  kset "ADDA_DL_CH2 DL_24CH_CH2" 0
  kset "ADDA_DL_CH3 DL_24CH_CH1" 0
  kset "ADDA_DL_CH4 DL_24CH_CH2" 0
  kset "RCV Mux" Open
  kset "Handset Volume" 2
  kset "I2SOUT4_CH1 DL_24CH_CH1" 1
  kset "I2SOUT4_CH2 DL_24CH_CH2" 1
}

# 跨 ColorOS 15/17 的探测：
#  1) media.audio_policy 的 Phone state + Num Active Tracks
#  2) dumpsys audio 里 STREAM_MUSIC 的 Devices: speaker
#  3) Android 17 的 AudioPlaybackConfiguration 行
#  4) audio_flinger 非 standby + 扬声器路由
PHONE=""
TRACKS=""
ROUTE=""
FALLBACK=0
FALLBACK_ACTIVE=0
FALLBACK_MISS=0
probe() {
  POL="$(dumpsys media.audio_policy 2>/dev/null | grep -E 'Phone state:|Num Active Tracks:' | head -4)"
  PHONE="$(printf '%s\n' "$POL" | sed -n 's/.*Phone state: *//p' | head -1)"
  TRACKS="$(printf '%s\n' "$POL" | sed -n 's/.*Num Active Tracks: *//p' | head -1)"
  ROUTE="$(dumpsys audio 2>/dev/null | grep -A20 'STREAM_MUSIC' | grep -m1 'Devices:')"
  [ -z "$ROUTE" ] && ROUTE="$(dumpsys audio 2>/dev/null | grep -m1 'Devices:.*speaker')"
}

media_on_speaker() {
  case "$PHONE" in ''|*AUDIO_MODE_NORMAL*) ;; *) return 1 ;; esac
  route_ok=0
  case "$ROUTE" in *speaker*) route_ok=1 ;; esac

  # Num Active Tracks 在 ColorOS 15/17 都有；有值就按它判断，避免多余 dumpsys
  case "$TRACKS" in
    ''|*[!0-9]*)
      # 字段缺失：退回播放器明细 / flinger
      if dumpsys audio 2>/dev/null | grep -qE 'deviceIds:\[[^]]*2[^]]*\].*state:started.*usage=USAGE_(MEDIA|GAME|UNKNOWN)'; then
        return 0
      fi
      if [ "$route_ok" = 1 ] && dumpsys media.audio_flinger 2>/dev/null | grep -q 'Standby: no'; then
        return 0
      fi
      return 1
      ;;
    *)
      if [ "$TRACKS" -gt 0 ] && [ "$route_ok" = 1 ]; then
        FALLBACK_ACTIVE=0
        FALLBACK_MISS=0
        return 0
      fi
      if [ "$route_ok" != 1 ]; then
        FALLBACK_ACTIVE=0
        FALLBACK_MISS=0
        return 1
      fi
      # Num Active Tracks 不可靠时，用 flinger 兜底；结果做粘滞，避免 active/hold 抖动
      FALLBACK=$((FALLBACK+1))
      if [ $((FALLBACK % 2)) -eq 0 ]; then
        if dumpsys media.audio_flinger 2>/dev/null | grep -q 'Standby: no'; then
          FALLBACK_ACTIVE=1
          FALLBACK_MISS=0
        else
          FALLBACK_MISS=$((FALLBACK_MISS+1))
          [ "$FALLBACK_MISS" -ge 2 ] && FALLBACK_ACTIVE=0
        fi
      fi
      [ "$FALLBACK_ACTIVE" = 1 ] && return 0
      return 1
      ;;
  esac
}

apply() {
  mode="$1"; level="$2"
  kset "ADDA_DL_CH1 DL_24CH_CH1" 1
  kset "ADDA_DL_CH2 DL_24CH_CH2" 1
  kset "ADDA_DL_CH3 DL_24CH_CH1" 1
  kset "ADDA_DL_CH4 DL_24CH_CH2" 1
  kset "RCV Mux" "HS DAC"
  kset "Handset Volume" "$level"
  if [ "$mode" = 2 ]; then
    kset "I2SOUT4_CH1 DL_24CH_CH1" 0
    kset "I2SOUT4_CH2 DL_24CH_CH2" 0
  else
    kset "I2SOUT4_CH1 DL_24CH_CH1" 1
    kset "I2SOUT4_CH2 DL_24CH_CH2" 1
  fi
}

# 单实例：已有 daemon 就退出，避免两个 daemon 互相 apply/restore 造成听筒卡顿
if [ -f "$PIDF" ]; then
  old="$(cat "$PIDF" 2>/dev/null)"
  if [ -n "$old" ] && [ "$old" != "$$" ] && kill -0 "$old" 2>/dev/null; then
    cmd="$(tr '\0' ' ' < "/proc/$old/cmdline" 2>/dev/null)"
    case "$cmd" in
      *duad.sh*) echo "$(date '+%m-%d %H:%M:%S') another daemon pid=$old -> exit" >> "$LOG" 2>/dev/null; exit 0 ;;
    esac
  fi
fi
echo $$ > "$PIDF" 2>/dev/null
log "daemon start pid=$$"
if ! check_supported; then
  touch "$STATE/unsupported" 2>/dev/null
  echo "unsupported" > "$STATE/status" 2>/dev/null
  exit 1
fi
rm -f "$STATE/unsupported" 2>/dev/null

ensure_applied() {
  mode="$1"; lv="$2"
  [ -z "$lv" ] && lv=10
  cur_rcv="$(kget 'RCV Mux')"
  cur_adda="$(kget 'ADDA_DL_CH1 DL_24CH_CH1')"
  cur_i2s="$(kget 'I2SOUT4_CH1 DL_24CH_CH1')"
  drift=0
  [ "$cur_rcv" != "HS DAC" ] && drift=1
  [ "$cur_adda" != "1" ] && drift=1
  if [ "$mode" = 2 ]; then
    [ "$cur_i2s" != "0" ] && drift=1
  else
    [ "$cur_i2s" != "1" ] && drift=1
  fi
  if [ "$drift" = 1 ]; then
    apply "$mode" "$lv"
    log "reassert mode=$mode level=$lv (rcv=$cur_rcv adda=$cur_adda i2s=$cur_i2s)"
  fi
}

APPLIED=0
LAST_MODE=-1
LAST_LEVEL=-1
LAST_STATE=""
HOLD_LOGGED=0
IDLE=0
SEC=0
trap 'restore; rm -rf "$DLOCK" 2>/dev/null; log "daemon stop"; exit 0' EXIT

while :; do
  if [ -f "$MODDIR/disable" ]; then
    restore
    log "module disabled -> restore + exit"
    exit 0
  fi
  mode="$(geti $MODE_KEY 0)"
  level="$(geti $LEVEL_KEY 10)"
  follow="$(geti $FOLLOW_KEY 0)"
  ratio="$(geti $RATIO_KEY 60)"

  if [ "$mode" = 0 ]; then
    if [ "$APPLIED" = 1 ]; then restore; APPLIED=0; log "off -> restore"; fi
    IDLE=0
    HOLD_LOGGED=0
    echo "idle mode=0" > "$STATE/status" 2>/dev/null
    sleep 2
    SEC=$((SEC+2))
    [ $((SEC % 60)) -lt 2 ] && log "heartbeat idle mode=0"
    continue
  fi

  probe

  if ! media_on_speaker; then
    if [ "$APPLIED" = 1 ]; then
      IDLE=$((IDLE+2))
      normal=0
      case "$PHONE" in ''|*AUDIO_MODE_NORMAL*) normal=1 ;; esac
      route_ok=0
      case "$ROUTE" in *speaker*) route_ok=1 ;; esac

      # 来电 / 路由明确不是扬声器 / 超过 15 秒没有媒体 -> 恢复；
      # 否则保持通路，避免抖音视频之间短暂停顿导致听筒反复开关。
      if [ "$normal" = 0 ] || [ "$IDLE" -ge 15 ] || { [ -n "$ROUTE" ] && [ "$route_ok" = 0 ]; }; then
        restore
        APPLIED=0
        IDLE=0
        HOLD_LOGGED=0
        log "restore (phone=$PHONE route=$ROUTE grace done)"
        LAST_STATE="restored"
      else
        echo "hold mode=$mode idle=$IDLE tracks=$TRACKS route=$ROUTE phone=$PHONE" > "$STATE/status" 2>/dev/null
        ensure_applied "$mode" "$LAST_LEVEL"
        if [ "$HOLD_LOGGED" = 0 ]; then
          log "hold earpiece (idle=$IDLE tracks=$TRACKS route=$ROUTE phone=$PHONE)"
          HOLD_LOGGED=1
        fi
        LAST_STATE="hold"
      fi
    else
      echo "idle mode=$mode tracks=$TRACKS route=$ROUTE phone=$PHONE" > "$STATE/status" 2>/dev/null
      [ "$LAST_STATE" != "idle" ] && log "idle (tracks=$TRACKS route=$ROUTE phone=$PHONE)"
      LAST_STATE="idle"
      HOLD_LOGGED=0
    fi
    sleep 2
    SEC=$((SEC+2))
    [ $((SEC % 60)) -lt 2 ] && log "heartbeat idle tracks=$TRACKS route=$ROUTE phone=$PHONE"
    continue
  fi

  IDLE=0
  VOL="$(cmd media_session volume --stream 3 --get 2>/dev/null)"
  mv="$(printf '%s\n' "$VOL" | sed -n 's/.*volume is \([0-9][0-9]*\) in range \[0\.\.\([0-9][0-9]*\)\].*/\1/p' | head -1)"
  mmax="$(printf '%s\n' "$VOL" | sed -n 's/.*volume is \([0-9][0-9]*\) in range \[0\.\.\([0-9][0-9]*\)\].*/\2/p' | head -1)"
  [ -z "$mv" ] && mv=40
  [ -z "$mmax" ] && mmax=160
  if [ "$mv" -le 0 ]; then
    if [ "$APPLIED" = 1 ]; then restore; APPLIED=0; log "volume 0 -> restore"; fi
    echo "idle volume=0" > "$STATE/status" 2>/dev/null
    sleep 1
    continue
  fi

  if [ "$follow" = 1 ]; then
    lv=$(( mv * 18 * ratio / mmax / 100 ))
    [ "$lv" -lt 1 ] && lv=1
    [ "$lv" -gt 18 ] && lv=18
  else
    lv="$level"
    [ "$lv" -lt 0 ] && lv=0
    [ "$lv" -gt 18 ] && lv=18
  fi
  # 听筒比扬声器低 1 档
  lv=$((lv - 1))
  [ "$lv" -lt 1 ] && lv=1

  # 只在状态变化时写 mixer；稳定时只读不写，避免反复写同一路径造成卡顿
  if [ "$APPLIED" = 0 ] || [ "$mode" != "$LAST_MODE" ] || [ "$lv" != "$LAST_LEVEL" ]; then
    apply "$mode" "$lv"
    APPLIED=1
    LAST_MODE="$mode"
    LAST_LEVEL="$lv"
    log "apply mode=$mode level=$lv (media=$mv/$mmax follow=$follow ratio=$ratio tracks=$TRACKS route=$ROUTE)"
  else
    ensure_applied "$mode" "$lv"
  fi
  echo "active mode=$mode level=$lv media=$mv/$mmax tracks=$TRACKS route=$ROUTE" > "$STATE/status" 2>/dev/null
  LAST_STATE="active"
  sleep 1.5
  SEC=$((SEC+1))
  [ $((SEC % 60)) -lt 2 ] && log "heartbeat active level=$lv tracks=$TRACKS"
done
