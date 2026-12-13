#!/bin/sh
# Runs EmulatorUiCheck on a booted device and fails when the instrumentation
# crashes or reports a failure: `am instrument` exits 0 even on a crash, so the
# run is judged by its own output. Dumps the crash buffer on failure.
set -u
adb=${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb

"$adb" install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
"$adb" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
"$adb" shell am instrument -w -e class dev.plume.EmulatorUiCheck dev.plume.test/dev.plume.ActivityTest > instrument.log 2>&1
cat instrument.log

# This app's custom runner reports "N tests, 0 failures" instead of the standard "OK (N test)".
if ! grep -qE "[0-9]+ tests, 0 failures" instrument.log || grep -qE "INSTRUMENTATION_FAILED|shortMsg=Process crashed" instrument.log; then
    # The crash buffer survives the dead process.
    "$adb" exec-out logcat -d -b crash -b main > crash.log || true
    cat crash.log
    # T4a diagnostic: a heap the retention check dumped while a destroyed screen was still held.
    # files/ is internal storage (shell cannot read Android/data on API 30+); run-as works on this debuggable build.
    "$adb" exec-out run-as dev.plume cat files/retained.hprof > retained.hprof || true
    exit 1
fi
