#!/usr/bin/env bash
# Regression test for the adb timeouts in run-checks.sh, upgrade-check.sh and
# measure.sh. A stub adb (first on PATH, and at ANDROID_HOME/platform-tools/adb
# for the scripts that resolve it that way) sleeps 600s for one chosen
# subcommand (STUB_HANG, optionally narrowed by STUB_HANG_MATCH) and answers
# everything else with canned success output. Per-op limits are overridden to
# 2s via the ADB_*_TIMEOUT env vars the scripts read. A sleep shim caps the
# scripts' own sleeps at 0.1s so the test stays fast; the stub's hang uses the
# real sleep binary directly, and the timeouts under test are real.
#
# Evidence shown: with the patched scripts a hanging instrument/pull/dumpsys
# finishes in bounded time (the check is marked failed / the script fails);
# with the original scripts from the pinned pre-change commit the same hangs
# block until an outer `timeout 20` kills them (rc 124). Expected runtime is
# about 90s, most of it the three 20s outer timeouts on the originals.
#
# Usage: bash tools/ci/test-adb-timeouts.sh   (KEEP_WORK=1 keeps the temp dir)
set -u

repo_root=$(CDPATH= cd -- "$(dirname "$0")/../.." && pwd)
work=$(mktemp -d "${TMPDIR:-/tmp}/plume-adb-timeout-test.XXXXXX") || exit 1
trap 'if [ -z "${KEEP_WORK:-}" ]; then rm -rf "$work"; else echo "work kept at $work"; fi' EXIT

pass_count=0
fail_count=0
ok() { echo "PASS: $1"; pass_count=$((pass_count + 1)); }
bad() { echo "FAIL: $1"; fail_count=$((fail_count + 1)); }
expect_rc() { # desc actual want
    if [ "$2" = "$3" ]; then ok "$1 (rc=$2)"; else bad "$1 (rc=$2, want $3)"; fi
}
expect_contains() { # desc file needle
    if grep -qF "$3" "$2" 2>/dev/null; then ok "$1"; else bad "$1 (missing '$3' in $2)"; fi
}
expect_not_contains() { # desc file needle
    if grep -qF "$3" "$2" 2>/dev/null; then bad "$1 (unexpected '$3' in $2)"; else ok "$1"; fi
}
expect_file() { # desc file
    if [ -f "$2" ]; then ok "$1"; else bad "$1 (missing $2)"; fi
}

for tool in timeout git; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "FAIL: prerequisite '$tool' not found on PATH; cannot test timeouts without it"
        exit 1
    fi
done
real_sleep=$(command -v sleep) || { echo "FAIL: no sleep binary found"; exit 1; }

# Immutable main commit before the adb timeout fix (PR #406). Never use a
# moving ref like origin/main: once the PR merges it would contain the patched
# scripts and S4-S6 would compare the fix against itself.
baseline_rev=23f7bf73b04fe19a92c0dfb49f1c56084df0d581
if ! git -C "$repo_root" cat-file -e "$baseline_rev^{commit}" 2>/dev/null; then
    echo "FAIL: pinned baseline commit $baseline_rev is not available in $repo_root; cannot extract original scripts"
    exit 1
fi
orig_show() { # repo path
    git -C "$1" show "$baseline_rev:$2"
}

# --- Stub adb and sleep shim -------------------------------------------------
mkdir -p "$work/stubbin" "$work/sdk/platform-tools"
cat > "$work/stubbin/adb" <<'STUBEOF'
#!/bin/sh
# Stub adb: hangs (sleep 600) when STUB_HANG names a token in the arguments
# (and STUB_HANG_MATCH, if set, also appears); otherwise canned successes.
hang=
if [ -n "${STUB_HANG:-}" ]; then
    case " $* " in *" $STUB_HANG "*) hang=1 ;; esac
    if [ -n "$hang" ] && [ -n "${STUB_HANG_MATCH:-}" ]; then
        case "$*" in *"$STUB_HANG_MATCH"*) : ;; *) hang= ;; esac
    fi
fi
[ -n "$hang" ] && exec __REAL_SLEEP__ 600
# TotalTime of `am start`: 100, or the next line of the file STUB_TIMES names (100 again after its end, none for "none").
stub_time() {
    t=100
    if [ -s "${STUB_TIMES:-}" ]; then t=$(head -n 1 "$STUB_TIMES"); sed -i 1d "$STUB_TIMES"; fi
    [ "$t" = none ] || echo "TotalTime: $t"
}
case "$*" in
    install\ *) echo Success; exit 0 ;;
    push\ *) exit 0 ;;
    pull\ *) printf '%s\n' '<xml><node text="New in Plume" /></xml>' > "$3"; exit 0 ;;
    exec-out\ logcat*) echo 'crash log line'; exit 0 ;;
    logcat\ *) echo 'logcat line'; exit 0 ;;
    get-state) echo device; exit 0 ;;
    wait-for-device*) exit 0 ;;
    shell\ am\ instrument*) printf '%s\n' 'INSTRUMENTATION_STATUS: numtests=1' '1 tests, 0 failures'; exit 0 ;;
    shell\ am\ start*) printf '%s\n' 'Starting: Intent { cmp=dev.plume/.MainActivity }' 'Status: ok'; stub_time; exit 0 ;;
    shell\ run-as\ *\ cat\ *) cat "${STUB_HOME_XML:?stub home.xml fixture not set}"; exit 0 ;;
    shell\ dumpsys\ activity\ activities*) echo 'Hist #0 { abc dev.plume/.MainActivity }'; exit 0 ;;
    shell\ dumpsys\ gfxinfo*\ framestats*) printf '%s\n' '---PROFILE---' '1 2 3 4 5'; exit 0 ;;
    # 999 frames until the statistics are reset: those of the launch.
    shell\ dumpsys\ gfxinfo*\ reset) touch gfxinfo-reset; exit 0 ;;
    shell\ dumpsys\ gfxinfo*)
        n=999; [ -e gfxinfo-reset ] && n=10
        printf '%s\n' 'Janky frames: 0 (0.00%)' "Total frames rendered: $n" '95th percentile: 5ms'; exit 0 ;;
    shell\ dumpsys\ meminfo*) echo 'TOTAL PSS:       1234'; exit 0 ;;
    shell\ getprop\ sys.boot_completed) echo 1; exit 0 ;;
esac
exit 0
STUBEOF
cat > "$work/stubbin/sleep" <<'SLEEPEOF'
#!/bin/sh
exec __REAL_SLEEP__ 0.1
SLEEPEOF
sed -i "s#__REAL_SLEEP__#$real_sleep#g" "$work/stubbin/adb" "$work/stubbin/sleep"
chmod +x "$work/stubbin/adb" "$work/stubbin/sleep"
cp "$work/stubbin/adb" "$work/sdk/platform-tools/adb"
chmod +x "$work/sdk/platform-tools/adb"

# Seeded-prefs fixture the stub returns for `run-as cat shared_prefs/home.xml`.
cat > "$work/home.xml" <<'FIXEOF'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="theme">dark</string>
    <string name="glass_style">clear</string>
    <string name="row_size">large</string>
    <string name="top_bar">plume,wifi,apps,system,sources,timer</string>
    <string name="lock_pin">0123456789abcdef:e3b463436940c31a5d2c444c01d67f239d9b3eaba4d3f3e9ff8b568d35861792</string>
    <string name="icon_style">colour</string>
    <string name="wp_dark">plain:Pure black</string>
    <string name="wp_light">plain:Soft white</string>
    <string name="theme_pack">rail</string>
    <string name="seen_notes">1.7</string>
    <boolean name="wp_shared" value="true" />
    <boolean name="setup_shown" value="true" />
</map>
FIXEOF

export PATH="$work/stubbin:$PATH"
export ANDROID_HOME="$work/sdk"
export ADB_INSTALL_TIMEOUT=2 ADB_INSTRUMENT_TIMEOUT=2 ADB_INSTRUMENT_SMALL_TIMEOUT=2 ADB_INSTRUMENT_PARTS_TIMEOUT=2 ADB_INSTRUMENT_MOTION_TIMEOUT=2 ADB_INSTRUMENT_LAYOUT_TIMEOUT=2
export ADB_SHELL_TIMEOUT=2 ADB_DUMPSYS_TIMEOUT=2 ADB_LOGCAT_TIMEOUT=2
export ADB_FILE_TIMEOUT=2 ADB_UIAUTOMATOR_TIMEOUT=2
export STUB_HOME_XML="$work/home.xml"

# --- Replica repo so the scripts run their real relative paths --------------
# mode=new copies the worktree scripts, mode=orig extracts the pinned baseline.
make_replica() { # dir mode
    _dir=$1
    _mode=$2
    mkdir -p "$_dir/tools/ci/ui" "$_dir/tools/ci/upgrade" "$_dir/app/build/outputs/apk/debug" || return 1
    : > "$_dir/app/build/outputs/apk/debug/app-debug.apk"
    cat > "$_dir/gradlew" <<'GRADLEEOF'
#!/bin/sh
mkdir -p app/build/outputs/apk/debug
: > app/build/outputs/apk/debug/app-debug.apk
exit 0
GRADLEEOF
    chmod +x "$_dir/gradlew" || return 1
    if [ "$_mode" = orig ]; then
        orig_show "${orig_source:-$repo_root}" tools/ci/ui/run-checks.sh > "$_dir/tools/ci/ui/run-checks.sh" || return 1
        orig_show "${orig_source:-$repo_root}" tools/ci/upgrade/upgrade-check.sh > "$_dir/tools/ci/upgrade/upgrade-check.sh" || return 1
        orig_show "${orig_source:-$repo_root}" tools/ci/perf/measure.sh > "$_dir/tools/ci/perf-measure-orig.sh" || return 1
    else
        cp "$repo_root/tools/ci/ui/run-checks.sh" "$_dir/tools/ci/ui/run-checks.sh" || return 1
        cp "$repo_root/tools/ci/upgrade/upgrade-check.sh" "$_dir/tools/ci/upgrade/upgrade-check.sh" || return 1
    fi
    cp "$repo_root/tools/ci/ui/collect-diag.sh" "$_dir/tools/ci/ui/collect-diag.sh" || return 1
    git -C "$_dir" init -q || return 1
    git -C "$_dir" config user.email test@example.com || return 1
    git -C "$_dir" config user.name test || return 1
    git -C "$_dir" config commit.gpgsign false || return 1
    git -C "$_dir" add -A || return 1
    git -C "$_dir" commit -qm init || return 1
    git -C "$_dir" tag v1.8 || return 1
}

CASE_RC=
CASE_ELAPSED=
run_with_timeout() { # outer_seconds log_file command...
    _outer=$1
    _log=$2
    shift 2
    _start=$(date +%s)
    timeout "$_outer" "$@" > "$_log" 2>&1
    CASE_RC=$?
    CASE_ELAPSED=$(( $(date +%s) - _start ))
    echo "CASE rc=$CASE_RC elapsed=${CASE_ELAPSED}s outer=${_outer}s"
}

# --- R1: pinned baseline survives moved origin/main and local main -----------
# Replica whose origin/main and local main point at the patched worktree HEAD;
# the original scripts must still come from the pinned SHA, not those refs.
moved="$work/replica-moved-main"
orig_source="$repo_root"
if mkdir -p "$moved" \
    && git -C "$moved" init -q \
    && git -C "$moved" fetch -q "$repo_root" HEAD \
    && git -C "$moved" update-ref refs/heads/main FETCH_HEAD \
    && git -C "$moved" update-ref refs/remotes/origin/main FETCH_HEAD; then
    git -C "$moved" show origin/main:tools/ci/ui/run-checks.sh > "$work/moved-main-run-checks.sh" || bad "R1 moved main extraction failed"
    orig_show "$moved" tools/ci/ui/run-checks.sh > "$work/pinned-run-checks.sh" || bad "R1 pinned extraction failed"
    if [ -s "$work/moved-main-run-checks.sh" ] && [ -s "$work/pinned-run-checks.sh" ] \
        && ! cmp -s "$work/moved-main-run-checks.sh" "$work/pinned-run-checks.sh" \
        && grep -qF 'ADB_INSTRUMENT_TIMEOUT' "$work/moved-main-run-checks.sh" \
        && ! grep -qF 'ADB_INSTRUMENT_TIMEOUT' "$work/pinned-run-checks.sh"; then
        ok "R1 original run-checks extracted from pinned SHA while main and origin/main are patched"
        orig_source="$moved"
    else
        bad "R1 pinned extraction did not ignore moved main/origin/main"
    fi
else
    bad "R1 moved-main replica setup failed"
fi

# --- S1: patched run-checks, hanging instrument for Cue only -----------------
replica1="$work/replica-new-runchecks"
if make_replica "$replica1" new; then
    export STUB_HANG=instrument STUB_HANG_MATCH=CueSettingsCheck
    cd "$replica1" || exit 1
    run_with_timeout 60 "$work/s1.log" sh tools/ci/ui/run-checks.sh
    cd "$work" || exit 1
    expect_rc "S1 patched run-checks finishes on hanging Cue instrument" "$CASE_RC" 1
    expect_contains "S1 Cue recorded in failed-checks.txt" "$replica1/failed-checks.txt" "Cue"
    expect_contains "S1 later checks still ran" "$work/s1.log" "=== GalleryPreview"
    expect_contains "S1 summary lists only Cue as failed" "$work/s1.log" "FAILED checks: Cue"
    expect_file "S1 crash.log written" "$replica1/crash.log"
    expect_file "S1 diagnostics collected" "$replica1/diag/failed-checks.txt"
else
    bad "S1 replica setup failed"
fi

# --- S2: patched upgrade-check, hanging pull ---------------------------------
replica2="$work/replica-new-upgrade"
if make_replica "$replica2" new; then
    export STUB_HANG=pull STUB_HANG_MATCH=
    cd "$replica2" || exit 1
    run_with_timeout 60 "$work/s2.log" sh tools/ci/upgrade/upgrade-check.sh
    cd "$work" || exit 1
    expect_rc "S2 patched upgrade-check finishes on hanging pull" "$CASE_RC" 1
    expect_contains "S2 failure is reported" "$work/s2.log" "UPGRADE CHECK FAILED"
    expect_contains "S2 failure is the what's-new card assert" "$work/s2.log" "what's-new card"
else
    bad "S2 replica setup failed"
fi

# --- S3: patched measure.sh, hanging dumpsys ---------------------------------
mkdir -p "$work/perf-new"
export STUB_HANG=dumpsys STUB_HANG_MATCH=
cd "$work/perf-new" || exit 1
run_with_timeout 120 "$work/s3.log" sh "$repo_root/tools/ci/perf/measure.sh" dev.plume dev.plume.MainActivity
cd "$work" || exit 1
expect_rc "S3 patched measure.sh finishes on hanging dumpsys" "$CASE_RC" 0
expect_contains "S3 metrics still printed" "$work/s3.log" "cold_start_ms_median=100"
expect_contains "S3 a reading that did not come is failed, not 0" "$work/s3.log" "mem_nav_total_pss_kb=failed"
expect_contains "S3 framestats that did not come are failed" "$work/s3.log" "framestats_lines=failed"

# --- M1: measure.sh, median, worst and failed readings ------------------------
mkdir -p "$work/perf-median"
printf '%s\n' 900 100 none 200 400 > "$work/times"
export STUB_HANG= STUB_HANG_MATCH= STUB_TIMES="$work/times" RUNS=5
cd "$work/perf-median" || exit 1
run_with_timeout 120 "$work/m1.log" sh "$repo_root/tools/ci/perf/measure.sh" dev.plume dev.plume.MainActivity
cd "$work" || exit 1
unset STUB_TIMES RUNS
expect_rc "M1 measure.sh finishes" "$CASE_RC" 0
for line in 'cold_start_ms_runs=900 100 failed 200 400' cold_start_failed=1 cold_start_ms_median=300 cold_start_ms_worst=900 \
    frames_total=10 frames_janky=0 frame_p95_ms=5 mem_nav_total_pss_kb=1234; do
    expect_contains "M1 $line" "$work/m1.log" "$line"
done

# --- M2: measure.sh, no start gave a time --------------------------------------
mkdir -p "$work/perf-none"
printf '%s\n' none none > "$work/times"
export STUB_TIMES="$work/times" RUNS=2
cd "$work/perf-none" || exit 1
run_with_timeout 120 "$work/m2.log" sh "$repo_root/tools/ci/perf/measure.sh" dev.plume dev.plume.MainActivity
cd "$work" || exit 1
unset STUB_TIMES RUNS
for line in cold_start_failed=2 cold_start_ms_median=failed cold_start_ms_worst=failed; do
    expect_contains "M2 $line" "$work/m2.log" "$line"
done

# --- S4-S6: originals from pinned baseline block until outer timeout 20 ------
replica4="$work/replica-orig"
if make_replica "$replica4" orig; then
    export STUB_HANG=instrument STUB_HANG_MATCH=
    cd "$replica4" || exit 1
    run_with_timeout 20 "$work/s4.log" sh tools/ci/ui/run-checks.sh
    cd "$work" || exit 1
    expect_rc "S4 original run-checks blocks on hanging instrument (outer timeout)" "$CASE_RC" 124
    expect_not_contains "S4 original never reaches later checks" "$work/s4.log" "=== GalleryPreview"

    export STUB_HANG=pull STUB_HANG_MATCH=
    cd "$replica4" || exit 1
    run_with_timeout 20 "$work/s5.log" sh tools/ci/upgrade/upgrade-check.sh
    cd "$work" || exit 1
    expect_rc "S5 original upgrade-check blocks on hanging pull (outer timeout)" "$CASE_RC" 124

    mkdir -p "$work/perf-orig"
    export STUB_HANG=dumpsys STUB_HANG_MATCH=
    cd "$work/perf-orig" || exit 1
    run_with_timeout 20 "$work/s6.log" sh "$replica4/tools/ci/perf-measure-orig.sh" dev.plume dev.plume.MainActivity
    cd "$work" || exit 1
    expect_rc "S6 original measure.sh blocks on hanging dumpsys (outer timeout)" "$CASE_RC" 124
else
    bad "S4-S6 replica setup failed (pinned baseline scripts unavailable?)"
fi

echo "SUMMARY pass=$pass_count fail=$fail_count"
[ "$fail_count" -eq 0 ]
