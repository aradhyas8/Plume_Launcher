#!/bin/sh
# adb measurements on a booted Android TV emulator.
# usage: sh tools/ci/perf/measure.sh <package> <activity>
# prints key=value lines; the workflow turns them into the step summary. A reading that adb did not give is
# printed as failed and left out of the median, never counted as 0. RUNS sets the number of cold starts.
set -eu

pkg=${1:?usage: measure.sh <package> <activity>}
act=${2:?usage: measure.sh <package> <activity>}
runs=${RUNS:-3}
dpad_steps=20

log() { printf '%s=%s\n' "$1" "${2:-failed}"; }

# The median and the largest of the numbers on stdin, one on each line; nothing when there are none.
median() { sort -n | awk '{ v[NR] = $1 } END { if (NR) printf "%.0f\n", (v[int((NR + 1) / 2)] + v[int(NR / 2) + 1]) / 2 }'; }
largest() { sort -n | tail -n 1; }

# Bound every adb call with GNU timeout where available (as collect-diag.sh
# does): a hung device can block adb indefinitely. run_adb returns the real
# exit code (124 on timeout); inside a pipeline the empty output is logged as
# failed, standalone the set -e exit is the failure.
# Limits are seconds, roughly 3-5x the longest green-run (performance
# 49232826990) observation for each op, floored at 30s; overridable via env
# for tools/ci/test-adb-timeouts.sh. (The dead wait_boot() is gone: it was
# never called, and the workflow waits for boot itself.)
t_shell=${ADB_SHELL_TIMEOUT:-30}
t_dumpsys=${ADB_DUMPSYS_TIMEOUT:-30}

run_adb() {
    _adb_limit=$1
    shift
    if command -v timeout >/dev/null 2>&1; then
        timeout -k 5 "$_adb_limit" "$@"
    else
        "$@"
    fi
}

stop_app() { run_adb "$t_shell" adb shell am force-stop "$pkg" >/dev/null; }

# --- cold start ---
cold=
raw=
failed=0
i=1
while [ "$i" -le "$runs" ]; do
  stop_app
  sleep 3
  t=$(run_adb "$t_shell" adb shell am start -W -S "$pkg/$act" | tr -d '\r' | awk -F': ' '/TotalTime/ {print $2}')
  case $t in
    ''|*[!0-9]*) raw="$raw failed"; failed=$((failed + 1)) ;;
    *) raw="$raw $t"; cold="$cold$t
" ;;
  esac
  i=$((i + 1))
done
log cold_start_ms_runs "${raw# }"
log cold_start_failed "$failed"
log cold_start_ms_median "$(printf %s "$cold" | median)"
log cold_start_ms_worst "$(printf %s "$cold" | largest)"

# --- navigation + frame stats ---
stop_app
sleep 2
run_adb "$t_shell" adb shell am start -W "$pkg/$act" >/dev/null
sleep 5
# The launch has frames of its own: count from here.
reset=ok
run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" reset >/dev/null || reset=
i=0
while [ "$i" -lt "$dpad_steps" ]; do
  case $((i % 4)) in
    0) key=KEYCODE_DPAD_DOWN ;;
    1) key=KEYCODE_DPAD_UP ;;
    2) key=KEYCODE_DPAD_RIGHT ;;
    3) key=KEYCODE_DPAD_LEFT ;;
  esac
  run_adb "$t_shell" adb shell input keyevent "$key"
  sleep 1
  i=$((i + 1))
done
sleep 2
frames=$(run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" framestats | tr -d '\r')
# framestats: 120-frame window, column 5 = frame ready time; jank via gfxinfo summary
summary=
[ -z "$reset" ] || summary=$(run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" | tr -d '\r')
log frames_total "$(printf '%s\n' "$summary" | awk '/Total frames rendered/ {print $4; exit}')"
log frames_janky "$(printf '%s\n' "$summary" | awk '/Janky frames:/ {print $3; exit}')"
log frame_p95_ms "$(printf '%s\n' "$summary" | awk '/95th percentile/ {sub(/ms/, "", $3); print $3; exit}')"

# --- memory after navigation ---
nav_pss=$(run_adb "$t_dumpsys" adb shell dumpsys meminfo "$pkg" | tr -d '\r' | awk '/TOTAL PSS:/ {print $3}')
log mem_nav_total_pss_kb "$nav_pss"

# --- raw framestats dump for the artifact ---
printf '%s\n' "$frames" >> framestats-raw.txt
log framestats_lines "${frames:+$(printf '%s\n' "$frames" | wc -l)}"
