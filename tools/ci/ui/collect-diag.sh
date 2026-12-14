#!/bin/sh
# Collects failure diagnostics into diag/ (8 files) for upload by the calling
# workflow: logcat (all buffers), activity and window dumps, meminfo and
# gfxinfo for dev.plume, a screencap, the uiautomator hierarchy (20 s timeout)
# and the failed-checks list from run-checks.sh. The combined instrument.log
# copy is dropped to keep the count at 8; failed-checks.txt takes its place.
# Every command is best-effort: a dead device still leaves the files behind,
# empty or partial.
set -u
adb=${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb
if [ ! -x "$adb" ] && command -v adb >/dev/null 2>&1; then
    adb=adb
fi

mkdir -p diag

"$adb" logcat -d -b all > diag/logcat.txt 2>&1 || true
"$adb" shell dumpsys activity activities > diag/activities.txt 2>&1 || true
"$adb" shell dumpsys window windows > diag/window.txt 2>&1 || true
"$adb" shell dumpsys meminfo dev.plume > diag/meminfo.txt 2>&1 || true
"$adb" shell dumpsys gfxinfo dev.plume > diag/gfxinfo.txt 2>&1 || true
"$adb" exec-out screencap -p > diag/screencap.png 2>&1 || true

if command -v timeout >/dev/null 2>&1; then
    timeout 20 "$adb" shell uiautomator dump /sdcard/window_dump.xml > /dev/null 2>&1 || true
else
    "$adb" shell uiautomator dump /sdcard/window_dump.xml > /dev/null 2>&1 || true
fi
"$adb" pull /sdcard/window_dump.xml diag/uiautomator.xml > /dev/null 2>&1 || true
[ -f diag/uiautomator.xml ] || : > diag/uiautomator.xml

cp failed-checks.txt diag/failed-checks.txt 2>/dev/null || : > diag/failed-checks.txt

echo "Diagnostics collected in diag/:"
ls -1 diag
