#!/bin/sh
# adb measurements on a booted Android TV emulator.
# usage: sh tools/ci/perf/measure.sh <package> <activity>
# prints key=value lines; the workflow turns them into the step summary.
set -eu

pkg=${1:?usage: measure.sh <package> <activity>}
act=${2:?usage: measure.sh <package> <activity>}
runs=3
dpad_steps=20

log() { printf '%s=%s\n' "$1" "$2"; }

# Bound every adb call with GNU timeout where available (as collect-diag.sh
# does): a hung device can block adb indefinitely. run_adb returns the real
# exit code (124 on timeout); inside a pipeline the empty output falls back
# to the zero defaults below, standalone the set -e exit is the failure.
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
cold=0
i=1
while [ "$i" -le "$runs" ]; do
  stop_app
  sleep 3
  t=$(run_adb "$t_shell" adb shell am start -W -S "$pkg/$act" | tr -d '\r' | awk -F': ' '/TotalTime/ {print $2}')
  [ -n "$t" ] || t=0
  cold=$((cold + t))
  i=$((i + 1))
done
log cold_start_ms_total "$cold"
log cold_start_ms_median "$((cold / runs))"

# --- navigation + frame stats ---
stop_app
sleep 2
run_adb "$t_shell" adb shell am start -W "$pkg/$act" >/dev/null
sleep 5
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
janky=$(run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" | tr -d '\r' | awk '/Janky frames/ {print $3}' | sed 's/,//')
total=$(run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" | tr -d '\r' | awk '/Total frames rendered/ {print $4}')
percentile=$(run_adb "$t_dumpsys" adb shell dumpsys gfxinfo "$pkg" | tr -d '\r' | awk '/95th percentile/ {print $3}' | sed 's/ms//')
[ -n "$janky" ] || janky=0
[ -n "$total" ] || total=0
[ -n "$percentile" ] || percentile=0
log frames_total "$total"
log frames_janky "$janky"
log frame_p95_ms "$percentile"

# --- memory after navigation ---
nav_rss=$(run_adb "$t_dumpsys" adb shell dumpsys meminfo "$pkg" | tr -d '\r' | awk '/TOTAL PSS:/ {print $3}')
log mem_nav_total_pss_kb "${nav_rss:-0}"

# --- memory after theme switches (N switches, 3 runs, median) ---
theme_rss=0
i=1
while [ "$i" -le "$runs" ]; do
  n=0
  while [ "$n" -lt 6 ]; do
    run_adb "$t_shell" adb shell input keyevent KEYCODE_DPAD_CENTER
    sleep 1
    run_adb "$t_shell" adb shell input keyevent KEYCODE_BACK
    sleep 1
    n=$((n + 1))
  done
  r=$(run_adb "$t_dumpsys" adb shell dumpsys meminfo "$pkg" | tr -d '\r' | awk '/TOTAL PSS:/ {print $3}')
  theme_rss=$((theme_rss + ${r:-0}))
  i=$((i + 1))
done
log mem_theme_total_pss_kb "$((theme_rss / runs))"

# --- raw framestats dump for the artifact ---
printf '%s\n' "$frames" >> framestats-raw.txt
log framestats_lines "$(printf '%s\n' "$frames" | wc -l)"
