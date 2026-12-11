#!/bin/sh
# oneshot.sh DIR: one masked frame pair and one view dump of the Home screen, with no state changes.
# The theme and glass are whatever the TV is set to, so the same directory taken on two builds
# compares the two builds in identical settings. DIR must be a Windows path.
set -e
dir=$1
[ -n "$dir" ] || { echo "usage: oneshot.sh DIR" >&2; exit 1; }
mkdir -p "$dir"
adb shell am start -n dev.plume/.MainActivity >/dev/null 2>&1 || true
sleep 3
adb shell screencap /sdcard/one.raw
adb pull /sdcard/one.raw "$dir/frame1.raw" >/dev/null 2>&1
sleep 1
adb shell screencap /sdcard/one.raw
adb pull /sdcard/one.raw "$dir/frame2.raw" >/dev/null 2>&1
adb exec-out screencap -p > "$dir/shot.png"
adb shell uiautomator dump /sdcard/one.xml >/dev/null 2>&1 || true
adb pull /sdcard/one.xml "$dir/ui.xml" >/dev/null 2>&1
cmp -s "$dir/frame1.raw" "$dir/frame2.raw" || { echo "the two frames differ: the screen is not still" >&2; exit 2; }
echo "captured $dir"
