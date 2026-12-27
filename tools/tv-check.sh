#!/bin/sh
# tv-check.sh [--reset] <Check> [test name]: builds Plume, installs it over the old one and runs one device check on
# the plume-tv1080 emulator, starting it when needed and leaving it on. It stops at the first failure and never stops
# an emulator. CI does not use this script (see tools/ci/ui/run-checks.sh); docs/TESTING-POLICY.md says what to run.
set -u
cd "$(dirname "$0")/.." || exit 1
avd=plume-tv1080; snapshot=plume-ready; lock=/data/local/tmp/tv-check.lock
runner=app/src/androidTest/java/dev/plume/ActivityTest.kt; log=build/tv-check.log
sdk=${ANDROID_HOME:-${LOCALAPPDATA:-$HOME}/Android/Sdk}
serial=
die() { echo "tv-check: $*" >&2; exit 1; }
# Git Bash would turn /data/... into a Windows path.
adb() { MSYS_NO_PATHCONV=1 "$sdk/platform-tools/adb" "$@"; }
tv() { adb -s "$serial" "$@"; }
now() { date +%s; }
reset=; case ${1:-} in --reset) reset=1; shift ;; esac
check=${1:-}; only=${2:-}
# An unknown class would make ActivityTest run its HDMI and tuner tests instead.
[ -n "$check" ] && grep -q "(\"class\") == $check::class" "$runner" ||
    die "usage: tv-check.sh [--reset] <Check> [test name]. Checks: $(sed -n 's/.*("class") == \([A-Za-z]*\)::class.*/\1/p' "$runner" | sort | tr '\n' ' ')"
# The Plume emulator, and any other one.
others=; for s in $(adb devices | tr -d '\r' | sed -n 's/^\(emulator-[0-9]*\).*/\1/p'); do
    name=$(adb -s "$s" emu avd name 2>/dev/null | tr -d '\r' | head -n 1)
    if [ "$name" = "$avd" ]; then serial=$s; else others="$others $s (${name:-unknown})"; fi
done
[ -z "$others" ] || die "another emulator is running:$others. This script uses one emulator at a time and never stops another."
boot_start=$(now)
if [ -z "$serial" ]; then
    serial=emulator-5554; echo "Starting $avd"; mkdir -p build
    # -no-snapshot-save: every start is the same prepared state. A missing or unusable snapshot falls back to a full boot.
    nohup "$sdk/emulator/emulator" -avd "$avd" -port 5554 -snapshot "$snapshot" -no-snapshot-save -gpu host \
        -no-window -no-audio -no-boot-anim > build/tv-emulator.log 2>&1 < /dev/null &
    until [ "$(tv shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do
        [ $(($(now) - boot_start)) -lt 180 ] || die "$avd did not start in 180 s, see build/tv-emulator.log"; sleep 1
    done
fi
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -q --console=plain || die "the build failed"
# One run at a time: a second install would swap the app under a running check. A plain `am instrument` counts as well.
# A lock older than 15 minutes was left by a killed run (no check takes that long).
wait_start=$(now)
until tv shell "find $lock -maxdepth 0 -mmin +15 -exec rmdir {} \; 2>/dev/null; ! ps -A -o ARGS | grep -q '[A]m instrument' && mkdir $lock 2>/dev/null"; do
    [ "$(now)" != "$wait_start" ] || echo "Another check is using $avd, waiting"
    [ $(($(now) - wait_start)) -lt 600 ] || die "$avd was busy for 10 minutes"; sleep 5
done
# The stock launcher plays videos behind and between the checks and burns two cores: Settings goes in front of it.
park="am start -a android.settings.SETTINGS; am force-stop com.google.android.tvlauncher"
trap 'tv shell "am force-stop dev.plume; $park; rmdir $lock" >/dev/null 2>&1' EXIT
trap 'exit 130' INT TERM
# What a killed run or a fresh image leaves behind. The Play Store updates packages, which moves focus on Home. Google's
# check of adb installs waits 17 s for each APK.
tv shell "am force-stop dev.plume; wm size reset; wm density reset; settings delete system font_scale
    settings put global verifier_verify_adb_installs 0; $park
    pm list packages -e com.android.vending | grep -q vending && pm disable-user --user 0 com.android.vending
    am wait-for-broadcast-idle" >/dev/null 2>&1
# Not `pm clear`: an updated app without data opens the What's new card, which takes the focus.
[ -z "$reset" ] || tv uninstall dev.plume >/dev/null 2>&1
for apk in debug/app-debug androidTest/debug/app-debug-androidTest; do
    tv install -r -d "app/build/outputs/apk/$apk.apk" >/dev/null || die "installing $apk.apk failed"
done
# The What's new card needs an updated app, not a fresh install (WhatsNewCheck.updated()).
[ "$check" != WhatsNewCheck ] || tv install -r -d app/build/outputs/apk/debug/app-debug.apk >/dev/null ||
    die "installing app-debug.apk failed"
# A new install asks for this when Home opens, and the question takes the focus.
tv shell pm grant dev.plume android.permission.READ_TV_LISTINGS
tv shell am wait-for-broadcast-idle >/dev/null 2>&1
args="-e class dev.plume.$check -e stop true"
[ -z "$only" ] || args="$args -e only '$(printf %s "$only" | sed "s/'/'\\\\''/g")'"
limit=; if command -v timeout >/dev/null 2>&1 && timeout --version 2>/dev/null | grep -q GNU; then limit="timeout -k 5 840"; fi
MSYS_NO_PATHCONV=1 $limit "$sdk/platform-tools/adb" -s "$serial" shell \
    "am instrument -w $args dev.plume.test/dev.plume.ActivityTest" 2>&1 | tr -d '\r' | tee "$log" |
    grep --line-buffered -E 'stack=|tests, [0-9]+ failures|No test name|INSTRUMENTATION_FAILED|Process crashed' |
    sed -u 's/^INSTRUMENTATION_STATUS: stack=/FAIL /'
if grep -qE '^[1-9][0-9]* tests, 0 failures' "$log" && ! grep -qE 'INSTRUMENTATION_FAILED|Process crashed' "$log"; then
    echo "PASS $check${only:+ \"$only\"}"
else
    awk '/^INSTRUMENTATION_STATUS: test=/ { t = $0; sub(/.*test=/, "", t) } /^INSTRUMENTATION_STATUS_CODE: -2/ { print "Failed: " t }' "$log"
    die "$check failed or did not finish, see $log"
fi
