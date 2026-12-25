#!/bin/sh
# home-shots.sh DIR: one frame pair, one view dump and the recorded style of the Home screen.
# The theme and glass are whatever the TV is set to, so the same directory taken on two builds
# compares the two builds in identical settings; state.txt proves the settings really were identical.
# DIR must be a Windows path.
set -e
dir=$1
[ -n "$dir" ] || { echo "usage: home-shots.sh DIR" >&2; exit 1; }
mkdir -p "$dir"

style() { # the Style row's own text on the settings overview, e.g. "Dark · Frosted"
    adb shell uiautomator dump /sdcard/state.xml >/dev/null 2>&1 || true
    adb pull /sdcard/state.xml "$dir/state.xml" >/dev/null 2>&1
    python3 - "$dir/state.xml" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
pat = re.compile(r"^(Light|Dark|Wallpaper|Auto) · (Off|Frosted|Clear)$")
for m in re.finditer(r'text="([^"]*)"', xml):
    if pat.match(m.group(1)):
        print(m.group(1)); break
PY
}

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

# Record the style the frame was taken in. Without it, a capture on Off and a capture on Frosted
# read as a rendering regression, which is exactly the mistake this file exists to prevent.
adb shell input tap 1788 90 # the Plume settings icon
sleep 2
got=$(style)
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1
sleep 1
[ -n "$got" ] || { echo "the settings panel showed no style summary" >&2; exit 3; }
printf '%s\n' "$got" > "$dir/state.txt"
echo "captured $dir in $got"
