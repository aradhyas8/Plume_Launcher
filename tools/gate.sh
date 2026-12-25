#!/bin/sh
# gate.sh [BASE]: the mechanical gates of design/theme-engine-v2-plan.md section 9, run in one go, and
# the evidence kept when one fails. Every run writes a fresh directory under .gate-failures/<stamp>/
# so a failing report can never be overwritten by the next run.
#
#   PASS test  unit tests
#   PASS lint  no lint errors
#   PASS apk   release build
#   PASS rules pr-rules against BASE (default: main)
#
# Exit 0 only when all four pass.
set -u
base=${1:-main}
stamp=$(date +%Y%m%dT%H%M%S)
out=.gate-failures/$stamp
mkdir -p "$out"
fail=0
last=

keep() { # copy the evidence of the failure that just happened, before the next task overwrites it
    d=$out/$1
    mkdir -p "$d"
    cp -r app/build/test-results/testDebugUnitTest "$d/test-results" 2>/dev/null
    cp -r app/build/reports/tests/testDebugUnitTest "$d/reports" 2>/dev/null
    cp app/build/reports/lint-results-debug.html "$d/" 2>/dev/null
    cp app/build/reports/lint-results-debug.xml "$d/" 2>/dev/null
    cp "$out/$1.log" "$d/" 2>/dev/null
    echo "  evidence: $d"
}

run() {
    last=$1
    shift
    if "$@" > "$out/$last.log" 2>&1; then
        echo "PASS $last"
    else
        echo "FAIL $last  (log: $out/$last.log)"
        keep "$last"
        fail=1
    fi
}

echo "gate $stamp against $base"
run test ./gradlew :app:testDebugUnitTest --console=plain
run lint ./gradlew :app:lintDebug --console=plain
run apk  ./gradlew :app:assembleRelease --console=plain
if sh tools/pr-rules.sh "$base" > "$out/rules.log" 2>&1; then
    echo "PASS rules"
else
    echo "FAIL rules  (log: $out/rules.log)"
    fail=1
fi

if [ $fail -eq 0 ]; then
    echo "gate: all four pass"
    rmdir "$out" 2>/dev/null
else
    echo "gate: FAILED, evidence in $out"
fi
exit $fail
