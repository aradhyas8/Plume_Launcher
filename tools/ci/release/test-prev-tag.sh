#!/bin/bash
# Regression test for the baseline-tag logic in validate-release.sh.
#
# Builds a throwaway git repo with:
#   v1.7.1  code 10, name 1.7.1, perms A
#   v1.8    code 11, name 1.8,   perms A + SYSTEM_ALERT_WINDOW
#   main    commits after v1.8, still 1.8 / 11
# and asserts prev_tag + the versionCode row + the permission comparison
# for: main-after-1.8, dev 1.9/12, tag v1.9 at HEAD (12), tag v1.9 at HEAD
# with code 11, a tag build whose versionName did not change, and no tags.
#
# Only gradle_field, prev_tag, version_code_check and permissions are
# extracted from validate-release.sh; row/fail are stubbed with the same
# output/exit behaviour as the real ones.
set -eu

SCRIPT_DIR=$(cd "$(dirname "$0")" && pwd)
VALIDATE="${VALIDATE_RELEASE_SH:-$SCRIPT_DIR/validate-release.sh}"

row() { printf '| %s | %s | %s |\n' "$1" "$2" "$3"; }
fail() { row "$1" 'fail' "$2"; exit 1; }

for fn in gradle_field prev_tag version_code_check permissions; do
  eval "$(sed -n "/^${fn}()/,/^}/p" "$VALIDATE")"
  if ! declare -F "$fn" > /dev/null; then
    echo "FAIL: could not extract $fn() from $VALIDATE"
    exit 1
  fi
done

failures=0
check_eq() { # check_eq <desc> <expected> <actual>
  if [ "$2" = "$3" ]; then
    printf 'PASS: %s\n' "$1"
  else
    printf 'FAIL: %s (expected [%s], got [%s])\n' "$1" "$2" "$3"
    failures=$((failures + 1))
  fi
}
check_contains() { # check_contains <desc> <needle> <haystack>
  case "$3" in
    *"$2"*) printf 'PASS: %s\n' "$1" ;;
    *) printf 'FAIL: %s (missing [%s] in [%s])\n' "$1" "$2" "$3"; failures=$((failures + 1)) ;;
  esac
}

get_prev() {
  VERSION_NAME=$(gradle_field versionName)
  prev_actual=$(prev_tag) || prev_actual='NONE'
  [ -n "$prev_actual" ] || prev_actual='NONE'
}
run_version_check() { # sets globals VERSION_NAME VERSION_CODE ver_out ver_status
  VERSION_NAME=$(gradle_field versionName)
  VERSION_CODE=$(gradle_field versionCode)
  ver_status=0
  ver_out=$(version_code_check 2>&1) || ver_status=$?
}

WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
REPO="$WORK/repo"
mkdir -p "$REPO/app/src/main"
cd "$REPO"
git init -q -b main
git config user.email 'test@example.com'
git config user.name 'prev-tag test'
git config commit.gpgsign false
git config advice.detachedHead false
git config core.autocrlf false

PERM_A='android.permission.INTERNET android.permission.ACCESS_NETWORK_STATE'
PERM_SYSTEM='android.permission.SYSTEM_ALERT_WINDOW'

write_tree() { # write_tree <code> <name> <perm>...
  local code=$1 name=$2
  shift 2
  {
    printf 'android {\n'
    printf '    defaultConfig {\n'
    printf '        versionCode = %s\n' "$code"
    printf '        versionName = "%s"\n' "$name"
    printf '    }\n}\n'
  } > app/build.gradle.kts
  {
    printf '<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n'
    for perm in "$@"; do printf '  <uses-permission android:name="%s" />\n' "$perm"; done
    printf '</manifest>\n'
  } > app/src/main/AndroidManifest.xml
}
commit_all() {
  git add -A
  git commit -q -m "$1"
}

# v1.7.1 (10, 1.7.1, A), v1.8 (11, 1.8, A + SYSTEM_ALERT_WINDOW), then main
# commits after v1.8 still on 1.8 / 11.
write_tree 10 '1.7.1' $PERM_A
commit_all 'v1.7.1'
git tag v1.7.1
write_tree 11 '1.8' $PERM_A $PERM_SYSTEM
commit_all 'v1.8'
git tag v1.8
printf 'dev\n' > dev.txt
commit_all 'main after 1.8, still 1.8/11'
MAIN_AFTER=$(git rev-parse HEAD)

echo '--- main after 1.8 (still 1.8/11, no tag at HEAD)'
get_prev
check_eq 'baseline is v1.8' 'v1.8' "$prev_actual"
run_version_check
check_eq 'versionCode check exits 0' '0' "$ver_status"
check_contains 'versionCode row is skip (same version)' '| versionCode bump | skip | same version as v1.8' "$ver_out"
PREV_MANIFEST=$(git show 'v1.8:app/src/main/AndroidManifest.xml')
ADDED=$(comm -13 <(permissions "$PREV_MANIFEST" manifest) <(permissions "$(cat app/src/main/AndroidManifest.xml)" manifest))
check_eq 'permissions vs v1.8: no additions (no false SYSTEM_ALERT_WINDOW)' '' "$ADDED"

echo '--- dev 1.9/12 not tagged'
write_tree 12 '1.9' $PERM_A $PERM_SYSTEM
commit_all 'dev 1.9/12'
get_prev
check_eq 'baseline is v1.8' 'v1.8' "$prev_actual"
run_version_check
check_eq 'versionCode check exits 0' '0' "$ver_status"
check_contains 'versionCode row passes' '| versionCode bump | pass | 12 > 11 at v1.8' "$ver_out"

echo '--- tag v1.9 at HEAD (12)'
git tag v1.9
get_prev
check_eq 'baseline is v1.8 (HEAD tag skipped)' 'v1.8' "$prev_actual"
run_version_check
check_eq 'versionCode check exits 0' '0' "$ver_status"
check_contains 'versionCode row passes' '| versionCode bump | pass | 12 > 11 at v1.8' "$ver_out"

echo '--- tag v1.9 at HEAD with code 11 (no bump)'
git checkout -q "$MAIN_AFTER"
write_tree 11 '1.9' $PERM_A $PERM_SYSTEM
commit_all 'tag v1.9 attempt with code 11'
git tag -f v1.9 HEAD > /dev/null
get_prev
check_eq 'baseline is v1.8 (HEAD tag skipped)' 'v1.8' "$prev_actual"
run_version_check
check_eq 'versionCode check fails' '1' "$ver_status"
check_contains 'versionCode row fails' '| versionCode bump | fail | 11 is not greater than 11 at v1.8' "$ver_out"

echo '--- tag build where versionName unchanged (still 1.8)'
git checkout -q "$MAIN_AFTER"
printf 'x\n' >> dev.txt
commit_all 'tag build still 1.8/11'
git tag -f v1.9 HEAD > /dev/null
get_prev
check_eq 'baseline is v1.8 (HEAD tag skipped)' 'v1.8' "$prev_actual"
run_version_check
check_eq 'versionCode check fails' '1' "$ver_status"
check_contains 'versionCode row fails (release must change version)' '| versionCode bump | fail |' "$ver_out"
check_contains 'failure says a release must change version' 'must change version' "$ver_out"

echo '--- no tags'
for tag in $(git tag -l 'v*'); do git tag -d "$tag" > /dev/null; done
get_prev
check_eq 'no baseline tag' 'NONE' "$prev_actual"
run_version_check
check_eq 'versionCode check exits 0' '0' "$ver_status"
check_contains 'versionCode row is skip (no tags)' '| versionCode bump | skip | no previous v* tag' "$ver_out"

if [ "$failures" -ne 0 ]; then
  echo "RESULT: FAIL ($failures assertion(s) failed)"
  exit 1
fi
echo 'RESULT: PASS (all assertions passed)'
