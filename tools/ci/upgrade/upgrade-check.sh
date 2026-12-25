#!/bin/sh
# Upgrade check: install the v1.8 baseline, seed user prefs, force-stop, then
# install -r the current build over it and assert that (1) the seeded prefs in
# shared_prefs/home.xml survive unchanged, (2) exactly one MainActivity is in
# the task after launch, and (3) the what's-new card appears. Exits non-zero
# with a clear message on the first failed assert.
#
# Seeding writes home.xml directly via run-as (debug builds only); no CI script
# seeded prefs before this - the instrumented checks seed via prefs.edit().
# Two supporting seeds are not part of the preserved-prefs assert:
#   setup_shown=true  - otherwise the fresh-install setup card wins over the
#                       what's-new card on the upgraded launch.
#   seen_notes=1.7    - the current versionName is still 1.8 (same as the
#                       baseline), so the card shows only when seen_notes
#                       differs from it. Launching rewrites seen_notes, and
#                       MY_PACKAGE_REPLACED may auto-launch on install, so it
#                       is excluded from the unchanged assert below.
#   wp_shared=true    - otherwise onCreate rewrites wp_dark/wp_light from the
#                       current wallpaper choice on launch.
set -u
adb=${ANDROID_HOME:-/usr/local/lib/android/sdk}/platform-tools/adb
if [ ! -x "$adb" ] && command -v adb >/dev/null 2>&1; then
    adb=adb
fi

# Bound every adb call with GNU timeout where available (as collect-diag.sh
# does): a hung device can block adb indefinitely. run_adb returns the real
# exit code (124 on timeout) so the || fail / || true handling below is
# unchanged; the polling loops break on a timeout instead of retrying a dead
# device. Limits are seconds, roughly 3-5x the longest green-run (release
# 49345491757) observation for each op, floored at 30s (uiautomator keeps its
# existing 20s); overridable via env for tools/ci/test-adb-timeouts.sh.
t_install=${ADB_INSTALL_TIMEOUT:-120}
t_shell=${ADB_SHELL_TIMEOUT:-30}
t_dumpsys=${ADB_DUMPSYS_TIMEOUT:-30}
t_file=${ADB_FILE_TIMEOUT:-30}
t_uiautomator=${ADB_UIAUTOMATOR_TIMEOUT:-20}

run_adb() {
    _adb_limit=$1
    shift
    if command -v timeout >/dev/null 2>&1; then
        timeout -k 5 "$_adb_limit" "$@"
    else
        "$@"
    fi
}

pkg=dev.plume
base_tag=v1.8

fail() {
    echo "UPGRADE CHECK FAILED: $*" >&2
    exit 1
}

# Repo root from this script's location (tools/ci/upgrade/), so the caller may
# run it from anywhere; run-checks.sh invokes it from the root.
script_dir=$(dirname "$0")
root=$(CDPATH= cd -- "$script_dir/../../.." && pwd) || fail "cannot locate repo root from $0"
cd "$root" || fail "cannot cd to repo root $root"

current_apk=app/build/outputs/apk/debug/app-debug.apk
[ -f "$current_apk" ] || fail "current debug APK not found at $current_apk (build :app:assembleDebug first)"

tmp=$(mktemp -d "${TMPDIR:-/tmp}/plume-upgrade.XXXXXX") || fail "mktemp failed"
cleanup() {
    git worktree remove --force "$tmp/base" >/dev/null 2>&1 || rm -rf "$tmp/base"
    git worktree prune >/dev/null 2>&1 || true
    rm -rf "$tmp"
}
trap cleanup 0

# --- Build the baseline APK in a temp worktree at the tag -------------------
if ! git rev-parse -q --verify "refs/tags/$base_tag" >/dev/null 2>&1; then
    git fetch --depth 1 origin tag "$base_tag" >/dev/null 2>&1 \
        || git fetch origin "$base_tag" >/dev/null 2>&1 \
        || fail "tag $base_tag is not present locally and fetching it failed (shallow checkout?)"
fi
git worktree add --detach "$tmp/base" "$base_tag" >/dev/null 2>&1 \
    || fail "git worktree add $base_tag failed"
(cd "$tmp/base" && ./gradlew :app:assembleDebug --console=plain) \
    || fail "building the $base_tag debug APK failed"
base_apk="$tmp/base/app/build/outputs/apk/debug/app-debug.apk"
[ -f "$base_apk" ] || fail "baseline APK not produced at $base_apk"

# --- Install baseline and seed prefs ----------------------------------------
run_adb "$t_install" "$adb" install -r -d "$base_apk" >/dev/null || fail "installing the $base_tag APK failed"
# Force-stop before seeding: v1.8's MY_PACKAGE_REPLACED receiver auto-launches MainActivity holding a pre-seed prefs map; its apply() flush can overwrite the cp'd seed.
run_adb "$t_shell" "$adb" shell am force-stop "$pkg" || fail "am force-stop after baseline install failed"

# theme_pack=rail is unknown to v1.8 (pack pref postdates the tag); v1.8 never runs after seeding (force-stop before seeding and before the upgrade install), so it survives as an untouched entry in home.xml across install -r; no round-trip occurs.
cat > "$tmp/home.xml" <<'EOF'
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
EOF

run_adb "$t_file" "$adb" push "$tmp/home.xml" /data/local/tmp/plume-upgrade-home.xml >/dev/null 2>&1 \
    || fail "adb push of seed prefs failed"
run_adb "$t_shell" "$adb" shell run-as "$pkg" cp /data/local/tmp/plume-upgrade-home.xml shared_prefs/home.xml \
    || fail "seeding shared_prefs/home.xml via run-as failed (is the $base_tag debug APK installed and debuggable?)"
run_adb "$t_shell" "$adb" shell run-as "$pkg" rm -f shared_prefs/home.xml.bak >/dev/null 2>&1 || true

pull_prefs() {
    run_adb "$t_shell" "$adb" shell run-as "$pkg" cat shared_prefs/home.xml > "$1" 2>/dev/null
}

# The eight seeded settings from the plan (theme, glass, row size, top-bar
# order, PIN, icon style, wallpaper, pack) plus the two supporting booleans.
assert_prefs() {
    file=$1
    label=$2
    [ -s "$file" ] || fail "home.xml is empty or unreadable $label"
    expect_string() {
        grep -Fq "<string name=\"$1\">$2</string>" "$file" \
            || fail "pref $1=$2 lost or changed $label (home.xml: $(grep -o "name=\"$1\"[^<]*<[^>]*>[^<]*" "$file" | head -1))"
    }
    expect_bool() {
        grep -Fq "<boolean name=\"$1\" value=\"$2\" />" "$file" \
            || fail "pref $1=$2 lost or changed $label"
    }
    expect_string theme dark
    expect_string glass_style clear
    expect_string row_size large
    expect_string top_bar "plume,wifi,apps,system,sources,timer"
    expect_string lock_pin "0123456789abcdef:e3b463436940c31a5d2c444c01d67f239d9b3eaba4d3f3e9ff8b568d35861792"
    expect_string icon_style colour
    expect_string wp_dark "plain:Pure black"
    expect_string wp_light "plain:Soft white"
    expect_string theme_pack rail
    expect_bool wp_shared true
    expect_bool setup_shown true
}

pull_prefs "$tmp/seeded.xml"
assert_prefs "$tmp/seeded.xml" "after seeding"

# --- Force-stop, upgrade in place, assert prefs survived --------------------
run_adb "$t_shell" "$adb" shell am force-stop "$pkg" || fail "am force-stop failed"
run_adb "$t_install" "$adb" install -r "$current_apk" >/dev/null || fail "install -r of the current APK failed"
run_adb "$t_shell" "$adb" shell am wait-for-broadcast-idle >/dev/null 2>&1 || true

# Asserted before launch: launching legitimately rewrites seen_notes (and the
# theme crash-guard counter), and MY_PACKAGE_REPLACED may auto-launch the
# upgraded app on install. The seeded settings above are not rewritten by a
# launch, so this still proves force-stop + upgrade preserved them.
pull_prefs "$tmp/after.xml"
assert_prefs "$tmp/after.xml" "after upgrading $base_tag -> current"
echo "Upgrade check: seeded prefs preserved across force-stop and install -r"

# --- Launch and assert one MainActivity -------------------------------------
# Let Plume's own update receiver finish first: when it runs just after this launch, Android 12 opens a second Home
# screen. WhatsNewCheck covers that case.
run_adb "$t_shell" "$adb" shell am wait-for-broadcast-idle >/dev/null 2>&1 || true
start_out=$(run_adb "$t_shell" "$adb" shell am start -n "$pkg/.MainActivity" 2>&1) \
    || fail "launching upgraded MainActivity failed: $start_out"
case "$start_out" in
    *Error*) fail "launching upgraded MainActivity failed: $start_out" ;;
esac

count=0
acts=""
tries=0
while [ "$tries" -lt 15 ]; do
    acts=$(run_adb "$t_dumpsys" "$adb" shell dumpsys activity activities 2>/dev/null)
    rc=$?
    # A timeout means a dead device: fail below instead of retrying it.
    if [ "$rc" = 124 ] || [ "$rc" = 137 ]; then break; fi
    count=$(printf '%s\n' "$acts" | grep "Hist #" | grep -c "dev\.plume/\.MainActivity" || true)
    [ "$count" = "1" ] && break
    tries=$((tries + 1))
    sleep 1
done
if [ "$count" != "1" ]; then
    echo "$acts" >&2
    fail "expected exactly one MainActivity in the task after upgrade, found $count"
fi
echo "Upgrade check: exactly one MainActivity in the task"

# --- Assert the what's-new card ---------------------------------------------
found=""
tries=0
while [ "$tries" -lt 30 ]; do
    run_adb "$t_uiautomator" "$adb" shell uiautomator dump /sdcard/plume-upgrade.xml >/dev/null 2>&1 || true
    pull_rc=0
    run_adb "$t_file" "$adb" pull /sdcard/plume-upgrade.xml "$tmp/ui.xml" >/dev/null 2>&1 || pull_rc=$?
    # A timeout means a dead device: fail below instead of retrying it.
    if [ "$pull_rc" = 124 ] || [ "$pull_rc" = 137 ]; then break; fi
    if [ -f "$tmp/ui.xml" ] && grep -Fq "New in Plume" "$tmp/ui.xml"; then
        found=1
        break
    fi
    tries=$((tries + 1))
    sleep 1
done
[ -n "$found" ] || fail "what's-new card ('New in Plume ...') not found in uiautomator dump after upgrading and launching"
echo "Upgrade check: what's-new card present"
echo "Upgrade check passed: $base_tag -> current preserved prefs, single MainActivity, what's-new card shown"
