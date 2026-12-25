#!/bin/bash
# Release validation: run after assembleRelease/bundleRelease.
# Prints a markdown table to GITHUB_STEP_SUMMARY and exits non-zero on a real failure.
# A debug signing cert is expected on CI (no keystore.properties there) and is not a failure.
set -eu

APK_PATH="app/build/outputs/apk/release/app-release.apk"
AAB_PATH="app/build/outputs/bundle/release/app-release.aab"
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"

# one row to the console and to the job summary
row() { # row <check> <result> <detail>
  printf '| %s | %s | %s |\n' "$1" "$2" "$3" | tee -a "$SUMMARY"
}
fail() { # fail <check> <detail>
  row "$1" 'fail' "$2"
  exit 1
}

{
  echo '### Release validation'
  echo ''
  echo '| Check | Result | Detail |'
  echo '|---|---|---|'
} >> "$SUMMARY"

# version fields from app/build.gradle.kts, current tree or a git revision
gradle_field() { # gradle_field <field> [revision]
  local src
  if [ -n "${2:-}" ]; then src=$(git show "$2:app/build.gradle.kts") || return 1; else src=$(cat app/build.gradle.kts); fi
  printf '%s\n' "$src" | tr -d '\r' | grep "        $1 = " | head -n1 | sed 's/.*= //; s/"//g'
}

VERSION_NAME=$(gradle_field versionName)
VERSION_CODE=$(gradle_field versionCode)
[ -n "$VERSION_NAME" ] || fail 'versionName' 'not found in app/build.gradle.kts'
[ -n "$VERSION_CODE" ] || fail 'versionCode' 'not found in app/build.gradle.kts'

# check 1: versionName matches the newest '## x.y' heading in CHANGELOG.md (Unreleased does not count)
CHANGELOG_VERSION=$(grep -m1 '^## [0-9]' CHANGELOG.md | sed 's/^## //; s/\r$//')
if [ "$CHANGELOG_VERSION" != "$VERSION_NAME" ]; then
  fail 'versionName vs changelog' "build.gradle.kts has $VERSION_NAME, CHANGELOG.md has ${CHANGELOG_VERSION:-nothing}"
fi
row 'versionName vs changelog' 'pass' "$VERSION_NAME matches the newest CHANGELOG.md section"

# pick the baseline tag to compare against: the newest v* tag reachable from HEAD,
# skipping any tag that points at HEAD itself (on a tag checkout that is the tag
# being released). none left means there is nothing to compare.
prev_tag() {
  local tag head
  head=$(git rev-parse HEAD)
  for tag in $(git tag --merged HEAD -l 'v*' --sort=-version:refname); do
    if [ "$(git rev-parse "$tag^{commit}" 2>/dev/null || echo none)" != "$head" ]; then printf '%s' "$tag"; return 0; fi
  done
  return 1
}

# check 2: versionCode must increase between releases. While still on the
# released versionName (same-version development) there is nothing to enforce
# yet; on a tag build that situation means the release forgot to bump.
version_code_check() {
  local baseline baseline_name baseline_code
  if ! baseline=$(prev_tag); then
    row 'versionCode bump' 'skip' 'no previous v* tag'
    return 0
  fi
  baseline_name=$(gradle_field versionName "$baseline") || baseline_name=''
  baseline_code=$(gradle_field versionCode "$baseline") || baseline_code=''
  if [ "$baseline_name" = "$VERSION_NAME" ]; then
    if [ -n "$(git tag --points-at HEAD -l 'v*')" ]; then
      fail 'versionCode bump' "versionName $VERSION_NAME unchanged since $baseline on a tag build; a release must change version"
    fi
    row 'versionCode bump' 'skip' "same version as $baseline; bump enforced on release"
    return 0
  fi
  if [ -n "$baseline_code" ]; then
    # a non-numeric value would make -le error out, which the if reads as "greater"
    case "$VERSION_CODE$baseline_code" in *[!0-9]*) fail 'versionCode bump' "non-numeric versionCode: $VERSION_CODE vs $baseline_code at $baseline";; esac
    if [ "$VERSION_CODE" -le "$baseline_code" ]; then
      fail 'versionCode bump' "$VERSION_CODE is not greater than $baseline_code at $baseline"
    fi
    row 'versionCode bump' 'pass' "$VERSION_CODE > $baseline_code at $baseline"
  else
    row 'versionCode bump' 'skip' "no versionCode found at $baseline"
  fi
}
version_code_check

# build-tools binaries (aapt2, apksigner), highest version first
if [ -z "${ANDROID_HOME:-}" ] && [ -n "${ANDROID_SDK_ROOT:-}" ]; then ANDROID_HOME=$ANDROID_SDK_ROOT; fi
[ -n "${ANDROID_HOME:-}" ] || fail 'sdk' 'ANDROID_HOME is not set'
BT_DIR=$(ls -1 "$ANDROID_HOME/build-tools" 2>/dev/null | sort -V | tail -n1) || BT_DIR=''
[ -n "$BT_DIR" ] || fail 'sdk' "no build-tools under $ANDROID_HOME"
BT="$ANDROID_HOME/build-tools/$BT_DIR"
AAPT2=''
APKSIGNER=''
for name in aapt2 aapt2.exe; do
  if [ -f "$BT/$name" ]; then AAPT2="$BT/$name"; break; fi
done
for name in apksigner apksigner.bat apksigner.exe; do
  if [ -f "$BT/$name" ]; then APKSIGNER="$BT/$name"; break; fi
done
[ -n "$AAPT2" ] || fail 'sdk' "no aapt2 in $BT"
[ -n "$APKSIGNER" ] || fail 'sdk' "no apksigner in $BT"

# check 3: APK badging
[ -f "$APK_PATH" ] || fail 'apk exists' "not found at $APK_PATH"
BADGING=$("$AAPT2" dump badging "$APK_PATH")
PACKAGE=$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -n1)
[ "$PACKAGE" = 'dev.plume' ] || fail 'apk package' "expected dev.plume, got '${PACKAGE:-none}'"
row 'apk package' 'pass' 'dev.plume'

MIN_SDK=$(printf '%s\n' "$BADGING" | sed -n "s/^sdkVersion:'\([0-9]*\).*/\1/p" | head -n1)
if [ -z "$MIN_SDK" ]; then
  MIN_SDK=$(printf '%s\n' "$BADGING" | sed -n "s/^minSdkVersion:'\([0-9]*\).*/\1/p" | head -n1)
fi
case "${MIN_SDK:-}" in ''|*[!0-9]*) fail 'apk minSdk' 'could not read sdkVersion from badging';; esac
[ "$MIN_SDK" -ge 26 ] || fail 'apk minSdk' "$MIN_SDK is below 26"
row 'apk minSdk' 'pass' "$MIN_SDK >= 26"

if printf '%s\n' "$BADGING" | grep -q '^dependencies-info'; then
  fail 'apk dependenciesInfo' 'dependenciesInfo block present in badging'
fi
row 'apk dependenciesInfo' 'pass' 'absent'

# check 4: AAB integrity and manifest
[ -f "$AAB_PATH" ] || fail 'aab exists' "not found at $AAB_PATH"
aab_check() { # aab_check <mode: test|has-manifest>
  if command -v unzip > /dev/null 2>&1; then
    if [ "$1" = test ]; then unzip -t "$AAB_PATH" > /dev/null; else unzip -l "$AAB_PATH" | grep -q 'base/manifest/AndroidManifest.xml'; fi
  elif command -v python > /dev/null 2>&1 && python -c 'import zipfile' > /dev/null 2>&1; then
    python - "$AAB_PATH" "$1" << 'EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
if sys.argv[2] == 'test':
    sys.exit(1 if z.testzip() else 0)
sys.exit(0 if 'base/manifest/AndroidManifest.xml' in z.namelist() else 1)
EOF
  elif command -v py > /dev/null 2>&1; then
    py - "$AAB_PATH" "$1" << 'EOF'
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
if sys.argv[2] == 'test':
    sys.exit(1 if z.testzip() else 0)
sys.exit(0 if 'base/manifest/AndroidManifest.xml' in z.namelist() else 1)
EOF
  else
    fail 'aab integrity' 'no unzip or python available'
  fi
}
aab_check test || fail 'aab integrity' 'zip test failed'
row 'aab integrity' 'pass' 'zip test passed'
aab_check has-manifest || fail 'aab manifest' 'base/manifest/AndroidManifest.xml missing'
row 'aab manifest' 'pass' 'base/manifest/AndroidManifest.xml present'

# check 5: signature (debug cert is fine on CI, just report it)
CERTS=$("$APKSIGNER" verify --print-certs "$APK_PATH") || fail 'apk signature' 'apksigner verify failed'
SUBJECT=$(printf '%s\n' "$CERTS" | sed -n 's/.*DN: CN=//p' | head -n1)
if printf '%s\n' "$CERTS" | grep -qi 'debug'; then
  row 'apk signature' 'warn' "verified; debug certificate${SUBJECT:+ ($SUBJECT)}"
else
  row 'apk signature' 'pass' "verified${SUBJECT:+ ($SUBJECT)}"
fi

# check 6: no permission may appear now that did not appear at the comparison tag
permissions() { # permissions <badging-or-manifest-text> <source: apk|manifest>
  if [ "$2" = apk ]; then
    printf '%s\n' "$1" | sed -n "s/^uses-permission: name='\([^']*\)'.*/\1/p"
  else
    # flatten first: <uses-permission> can span several lines
    printf '%s\n' "$1" | tr '\n' ' ' | grep -o '<uses-permission[^>]*>' \
      | sed -n 's/.*name="\([^"]*\)".*/\1/p'
  fi | sort -u
}

CURRENT_PERMS=$(permissions "$BADGING" apk)
echo 'uses-permission list:'
printf '%s\n' "$CURRENT_PERMS" | sed 's/^/  /'

if PREV_TAG=$(prev_tag); then
  PREV_MANIFEST=$(git show "$PREV_TAG:app/src/main/AndroidManifest.xml") || PREV_MANIFEST=''
  if [ -n "$PREV_MANIFEST" ]; then
    PREV_PERMS=$(permissions "$PREV_MANIFEST" manifest)
    ADDED=$(comm -13 <(printf '%s\n' "$PREV_PERMS") <(printf '%s\n' "$CURRENT_PERMS"))
    REMOVED=$(comm -23 <(printf '%s\n' "$PREV_PERMS") <(printf '%s\n' "$CURRENT_PERMS"))
    if [ -n "$ADDED" ]; then
      fail 'permissions' "added since $PREV_TAG: $(printf '%s ' $ADDED)"
    fi
    if [ -n "$REMOVED" ]; then
      row 'permissions' 'pass' "no additions since $PREV_TAG (removed: $(printf '%s ' $REMOVED))"
    else
      row 'permissions' 'pass' "no additions since $PREV_TAG"
    fi
  else
    row 'permissions' 'skip' "no manifest at $PREV_TAG"
  fi
else
  row 'permissions' 'skip' 'no previous v* tag'
fi

row 'overall' 'pass' 'release validation passed'
