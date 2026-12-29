#!/bin/sh
# Runs EmulatorUiCheck and the isolated device checks on a booted device, each
# in its own instrumentation run, then the v1.8 -> current upgrade check
# (tools/ci/upgrade/upgrade-check.sh), and fails when any of them crashes or
# reports a failure: `am instrument` exits 0 even on a crash, so each run is
# judged by its own output. All checks run even when one fails; the failing
# names are summarised at the end and in the job summary. On failure the crash
# buffer is dumped and tools/ci/ui/collect-diag.sh collects diag/ for upload.
set -u
group=${1:-all}
case $group in
    all|home|themes|smoke) ;;
    *) echo "usage: run-checks.sh [all|home|themes|smoke]" >&2; exit 2 ;;
esac
adb=${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb

# Bound every adb call with GNU timeout where available (as collect-diag.sh
# does): a hung device can block adb indefinitely. run_adb returns the real
# exit code (124 on timeout) so the || exit 1 / || true handling below is
# unchanged; a timed-out instrument leaves no success line in its log, so it
# is recorded as a failed check and the loop continues. Limits are seconds,
# roughly 3-5x the longest green-run (release 49345491757) observation for
# each op, floored at 30s; overridable via env for tools/ci/test-adb-timeouts.sh.
t_install=${ADB_INSTALL_TIMEOUT:-120}
t_instrument=${ADB_INSTRUMENT_TIMEOUT:-240}
t_instrument_small=${ADB_INSTRUMENT_SMALL_TIMEOUT:-60}
# LayoutFitCheck: 18 pack x icon x display combinations plus restores, ~80 s locally.
t_instrument_layout=${ADB_INSTRUMENT_LAYOUT_TIMEOUT:-600}
# ThemePartsCheck: light and dark on Board and Desk, 38 tests: 142-171 s in six passing runs on an API 30 emulator,
# 224 s in one slowed by a second emulator (the 60 s small limit killed it after 16 tests). The limit is 2.7x the slowest.
t_instrument_parts=${ADB_INSTRUMENT_PARTS_TIMEOUT:-600}
# ThemeMotionCheck: Atlas, Desk and the shipped themes with motion, panels, pictures and five recreations; 141 s in one
# passing run on an API 30 emulator, the limit is 4x that.
t_instrument_motion=${ADB_INSTRUMENT_MOTION_TIMEOUT:-600}
# ThemeFocusCheck: Harbor (focus states, pages, titles, own icons) at two screen sizes; 132 s in one
# run on an API 30 emulator, the limit is 4.5x that.
t_instrument_focus=${ADB_INSTRUMENT_FOCUS_TIMEOUT:-600}
# InputFocusCheck: 146 s in one local run, 37 s of it the real wait after five wrong PINs. The limit is 4x that.
t_instrument_input=${ADB_INSTRUMENT_INPUT_TIMEOUT:-600}
t_shell=${ADB_SHELL_TIMEOUT:-30}
t_logcat=${ADB_LOGCAT_TIMEOUT:-30}

run_adb() {
    _adb_limit=$1
    shift
    if command -v timeout >/dev/null 2>&1; then
        timeout -k 5 "$_adb_limit" "$@"
    else
        "$@"
    fi
}

# The Play Store is off during the device checks so its package-change broadcasts
# do not disturb them. Restore only if this script disabled it.
play_store_disabled=0
restore_play_store() {
    [ "${play_store_disabled:-0}" = 1 ] || return 0
    if run_adb "$t_shell" "$adb" shell pm enable --user 0 com.android.vending >/dev/null 2>&1; then
        play_store_disabled=0
    fi
}
cleanup() {
    _rc=$?
    restore_play_store
    exit "$_rc"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

run_adb "$t_install" "$adb" install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
run_adb "$t_install" "$adb" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk || exit 1
run_adb "$t_shell" "$adb" shell am wait-for-broadcast-idle || true
# A new install asks for this when Home opens, and the system's question takes the focus from any check that comes first.
run_adb "$t_shell" "$adb" shell pm grant dev.plume android.permission.READ_TV_LISTINGS || exit 1

: > instrument.log
: > failed-checks.txt
failed=""
advisory_failed=""

# New checks are advisory until each has three clean CI runs, then remove it from this list.
advisory_checks="CueFocus InputFocus FocusState ColumnActions InstalledTheme Premium"
advisory() {
    case " $advisory_checks " in *" $1 "*) return 0 ;; esac
    return 1
}

# Group membership by check name: themes are the six theme checks, home is the rest,
# smoke is what has broken on Android 12 only.
theme_checks="ThemeParts ThemeMotion ThemeFocus InstalledTheme Premium LayoutFit"
wanted() {
    case $group in
        all) return 0 ;;
        themes) case " $theme_checks " in *" $1 "*) return 0 ;; esac; return 1 ;;
        home) case " $theme_checks " in *" $1 "*) return 1 ;; esac; return 0 ;;
        smoke) case $1 in EmulatorUiCheck|Back|WhatsNew|Upgrade) return 0 ;; esac; return 1 ;;
    esac
}

run_check() {
    wanted "$1" || return 0
    name=$1
    class=$2
    limit=${3:-$t_instrument_small}
    log="instrument-$name.log"
    echo "=== $name ($class) ==="
    rc=0
    run_adb "$limit" "$adb" shell am instrument -w -e class "$class" dev.plume.test/dev.plume.ActivityTest > "$log" 2>&1 || rc=$?
    # timeout kills only the local adb client: stop the run on the device too, so it cannot spill into the next check
    if [ "$rc" -eq 124 ] || [ "$rc" -eq 137 ]; then
        echo "$name timed out after ${limit}s" >> "$log"
        run_adb "$t_shell" "$adb" shell am force-stop dev.plume || true
    fi
    cat "$log"
    cat "$log" >> instrument.log

    # This app's custom runner reports "N tests, 0 failures" instead of the standard "OK (N test)".
    if ! grep -qE "^[1-9][0-9]* tests, 0 failures" "$log" || grep -qE "INSTRUMENTATION_FAILED|shortMsg=Process crashed" "$log"; then
        if advisory "$name"; then
            advisory_failed="$advisory_failed $name"
        else
            failed="$failed $name"
            echo "$name" >> failed-checks.txt
        fi
        # A killed or crashed run never reaches its finally: drop the state it may have left (the theme pack and the
        # settings it wrote in home.xml, the ThemeParts banner fixture, font scale) so the next check starts like the first
        # one did. Only those keys go: the rest of home.xml (What's new seen, setup shown) is still wanted by the next check.
        run_adb "$t_shell" "$adb" shell am force-stop dev.plume || true
        run_adb "$t_shell" "$adb" shell "run-as dev.plume sed -i -E '/name=\"(theme_pack|theme|sort|order|theme_fails|theme_crash|lock_pin)\"|name=\"theme_set\./d' shared_prefs/home.xml" || true
        run_adb "$t_shell" "$adb" shell run-as dev.plume rm -f shared_prefs/home.xml.bak files/app-pictures/dev.plume.test.parts0-banner.png || true
        run_adb "$t_shell" "$adb" shell settings delete system font_scale || true
    fi
}

# Off from the first check to LayoutFit: on a fresh emulator the Play Store updates itself, and each package change
# makes Home reload its apps row while EmulatorUiCheck waits for focus on a tile.
if [ "$(run_adb "$t_shell" "$adb" shell getprop ro.kernel.qemu 2>/dev/null | tr -d '\r')" = 1 ] &&
    run_adb "$t_shell" "$adb" shell pm list packages --user 0 -e com.android.vending 2>/dev/null | grep -qx "package:com.android.vending"; then
    play_store_disabled=1
    if run_adb "$t_shell" "$adb" shell pm disable-user --user 0 com.android.vending >/dev/null 2>&1; then
        # Let the package-change broadcast settle before the first check.
        run_adb "$t_shell" "$adb" shell am wait-for-broadcast-idle >/dev/null 2>&1 || true
    fi
fi
run_check EmulatorUiCheck dev.plume.EmulatorUiCheck "$t_instrument"
run_check BackgroundTaskRetention dev.plume.BackgroundTaskRetentionCheck
run_check Cue dev.plume.CueSettingsCheck
run_check IconPacks dev.plume.IconPacksCheck
run_check SettingsTransfer dev.plume.SettingsTransferCheck
run_check WallpaperUploads dev.plume.WallpaperUploadsCheck
run_check CardLinks dev.plume.CardLinksCheck
run_check ListEnds dev.plume.ListEndsCheck
run_check Back dev.plume.BackCheck
run_check HoldSettings dev.plume.HoldSettingsCheck
run_check FocusState dev.plume.FocusStateCheck "$t_instrument"
run_check ColumnActions dev.plume.ColumnActionsCheck "$t_instrument"
run_check InputFocus dev.plume.InputFocusCheck "$t_instrument_input"
# The two sample themes of the debug build (board, desk): parts, settings, states, lists.
run_check ThemeParts dev.plume.ThemePartsCheck "$t_instrument_parts"
# Phase 3A of the theme engine: motion, enter and exit, layers, panels, baked pictures (Atlas, and Desk's note card).
run_check ThemeMotion dev.plume.ThemeMotionCheck "$t_instrument_motion"
# Theme refinements: focus states, pages, two-size titles, power, own icons, 960 and 1280 dp (Harbor).
run_check ThemeFocus dev.plume.ThemeFocusCheck "$t_instrument_focus"
# A signed theme package read with Android's own ZIP, signature and picture code.
# 55 s in run 52474163684, too close to the 60 s small limit.
run_check InstalledTheme dev.plume.InstalledThemeCheck "$t_instrument"
# The Premium page: pairing, theme installs and errors against a small server inside the test.
run_check Premium dev.plume.PremiumCheck "$t_instrument"
run_check AppPictures dev.plume.AppPicturesCheck
run_check GalleryPreview dev.plume.GalleryPreviewTest
# It lets Plume draw over other apps, and that stays on: after the other Home checks.
run_check CueFocus dev.plume.CueFocusCheck "$t_instrument"
# Every bundled pack x mono/banner x 720p@213, 1080p@320, 1080p@240 (includes CardsFitCheck). It resets the
# display itself, also on failure; the reset here covers a killed run. Runs last among device checks so
# leaked app state or display cannot affect earlier checks.
run_check LayoutFit dev.plume.LayoutFitCheck "$t_instrument_layout"
run_adb "$t_shell" "$adb" shell wm size reset || true
run_adb "$t_shell" "$adb" shell wm density reset || true
# The What's new card needs an updated app, not a fresh install. Last, so that no other check gets the card.
run_adb "$t_install" "$adb" install -r app/build/outputs/apk/debug/app-debug.apk || true
run_check WhatsNew dev.plume.WhatsNewCheck
restore_play_store

if wanted Upgrade; then
    echo "=== Upgrade (v1.8 -> current) ==="
    if ! sh tools/ci/upgrade/upgrade-check.sh; then
        failed="$failed Upgrade"
        echo "Upgrade" >> failed-checks.txt
    fi
fi

if [ -n "$failed" ]; then
    echo "FAILED checks:$failed"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
        {
            echo "## UI integration failed (required check)"
            echo ""
            echo "Failing checks:$failed"
            [ -z "$advisory_failed" ] || echo "Advisory failures (non-blocking):$advisory_failed"
            echo ""
            echo "Diagnostics are uploaded as the \`diag-<api>-<checks>\` artifact (for example \`diag-30-home\`; see the failed run)."
        } >> "$GITHUB_STEP_SUMMARY"
    fi
    # The crash buffer survives the dead process.
    run_adb "$t_logcat" "$adb" exec-out logcat -d -b crash -b main > crash.log || true
    cat crash.log
    sh tools/ci/ui/collect-diag.sh || true
    exit 1
fi

if [ -n "$advisory_failed" ]; then
    echo "ADVISORY failures (non-blocking):$advisory_failed"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then
        {
            echo "## Advisory device checks failed (non-blocking)"
            echo ""
            echo "Advisory checks:$advisory_failed"
            echo ""
        } >> "$GITHUB_STEP_SUMMARY"
    fi
    echo "Required device checks passed ($group); advisory failures:$advisory_failed"
else
    echo "All device checks passed ($group)"
fi
