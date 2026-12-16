#!/bin/sh
# Collects failure diagnostics into diag/ (8 files, plus layoutfit/ screencaps when
# LayoutFitCheck failed) for upload by the calling
# workflow: logcat (all buffers), activity and window dumps, meminfo and
# gfxinfo for dev.plume, a screencap, the uiautomator hierarchy (20 s timeout)
# and the failed-checks list from run-checks.sh. The combined instrument.log
# copy is dropped to keep the count at 8; failed-checks.txt takes its place.
# Every command is best-effort: a dead device still leaves the files behind,
# empty or partial.
# Where GNU timeout exists (CI runners), every adb call is time-bounded (30 s;
# uiautomator dump 20 s; the device probe 10 s), and the first call that
# times out skips the rest: with the device offline or gone, adb can block
# indefinitely, which once burned the rest of a CI job's timeout with no
# diagnostics uploaded. When the probe does not report "device", the device
# calls are skipped (a note goes into logcat.txt, keeping the 8-file count)
# and the same 8 files are still produced, empty except for that note.
set -u
adb=${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb
if [ ! -x "$adb" ] && command -v adb >/dev/null 2>&1; then
    adb=adb
fi

# Run a command under GNU timeout (present on ubuntu runners) where
# available; fall back to a plain call where it is not, as the uiautomator
# dump did before.
adb_hung=
run_adb() {
    _adb_limit=$1
    shift
    [ -z "$adb_hung" ] || return 0
    if command -v timeout >/dev/null 2>&1; then
        timeout -k 5 "$_adb_limit" "$@"
        # 124: timed out; 137: killed after -k. The device is not answering: skip the rest.
        case $? in 124|137) adb_hung=1 ;; esac
    else
        "$@" || true
    fi
    return 0
}

mkdir -p diag

device_state=$(run_adb 10 "$adb" get-state 2>/dev/null)

if [ "$device_state" != "device" ]; then
    printf 'adb device unavailable (get-state: %s); device diagnostics skipped\n' \
        "${device_state:-none}" > diag/logcat.txt
    : > diag/activities.txt
    : > diag/window.txt
    : > diag/meminfo.txt
    : > diag/gfxinfo.txt
    : > diag/screencap.png
    : > diag/uiautomator.xml
else
    run_adb 30 "$adb" logcat -d -b all > diag/logcat.txt 2>&1
    run_adb 30 "$adb" shell dumpsys activity activities > diag/activities.txt 2>&1
    run_adb 30 "$adb" shell dumpsys window windows > diag/window.txt 2>&1
    run_adb 30 "$adb" shell dumpsys meminfo dev.plume > diag/meminfo.txt 2>&1
    run_adb 30 "$adb" shell dumpsys gfxinfo dev.plume > diag/gfxinfo.txt 2>&1
    run_adb 30 "$adb" exec-out screencap -p > diag/screencap.png 2>&1
    # LayoutFitCheck leaves one screencap per failing pack/style/display combination.
    run_adb 30 "$adb" pull /data/local/tmp/layoutfit diag/ > /dev/null 2>&1

    run_adb 20 "$adb" shell uiautomator dump /sdcard/window_dump.xml > /dev/null 2>&1
    run_adb 30 "$adb" pull /sdcard/window_dump.xml diag/uiautomator.xml > /dev/null 2>&1
    [ -f diag/uiautomator.xml ] || : > diag/uiautomator.xml
fi

cp failed-checks.txt diag/failed-checks.txt 2>/dev/null || : > diag/failed-checks.txt

echo "Diagnostics collected in diag/:"
ls -1 diag
