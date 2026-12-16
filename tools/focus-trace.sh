#!/usr/bin/env bash
# Golden focus trace for the MainActivity refactor (design/archive/refactor-plan.md).
# Opens Plume's Home, sends a fixed list of D-pad keys and prints the focused element after each key.
# It never sends OK, Home or Back. It stops when focus leaves Plume's Home screen or a dump fails,
# because a stray Left/Right in a settings page changes a setting.
#
# Usage: tools/focus-trace.sh [adb-serial] > design/focus-trace-<step>.txt
# Compare: diff design/focus-trace-s0.txt design/focus-trace-<step>.txt
set -euo pipefail

adb=(adb)
[ $# -ge 1 ] && adb=(adb -s "$1")

keys=(
  RIGHT RIGHT RIGHT RIGHT RIGHT RIGHT RIGHT RIGHT RIGHT
  LEFT LEFT LEFT LEFT LEFT LEFT LEFT LEFT LEFT
  DOWN RIGHT RIGHT RIGHT RIGHT RIGHT LEFT LEFT LEFT LEFT LEFT
  DOWN UP UP
  UP RIGHT RIGHT RIGHT LEFT LEFT LEFT DOWN
)

# Prints "id|text|desc|bounds" of the focused node, or fails.
focused() {
  local xml
  xml=$("${adb[@]}" shell 'rm -f /sdcard/ft.xml; uiautomator dump /sdcard/ft.xml >/dev/null 2>&1 && cat /sdcard/ft.xml') || return 1
  case $xml in *'<hierarchy'*) ;; *) return 1 ;; esac
  # A visible settings panel or All apps grid means focus left Home: stop before any key moves a setting.
  case $xml in *'dev.plume:id/settingsPanel'*|*'dev.plume:id/allAppsGrid'*) return 1 ;; esac
  local node
  node=$(printf '%s' "$xml" | sed 's/<node /\n<node /g' | grep 'focused="true"' | grep 'package="dev.plume"' | tail -1) || return 1
  [ -n "$node" ] || return 1
  attr() { printf '%s' "$node" | sed -n "s/.* $1=\"\([^\"]*\)\".*/\1/p"; }
  printf '%s|%s|%s|%s\n' "$(attr resource-id)" "$(attr text)" "$(attr content-desc)" "$(attr bounds)"
}

"${adb[@]}" shell input keyevent KEYCODE_WAKEUP
"${adb[@]}" shell am start -a android.intent.action.MAIN -c android.intent.category.HOME -n dev.plume/.MainActivity >/dev/null
sleep 2
"${adb[@]}" shell dumpsys window | grep -q 'mCurrentFocus=.*dev.plume/dev.plume.MainActivity' || { echo "Plume is not in front" >&2; exit 1; }

now=$(focused) || { echo "start: no focus in Home" >&2; exit 1; }
echo "0 START $now"
i=0
for k in "${keys[@]}"; do
  i=$((i + 1))
  "${adb[@]}" shell input keyevent "KEYCODE_DPAD_$k"
  sleep 0.6
  now=$(focused) || { echo "$i $k: focus left Home or dump failed; stopped" >&2; exit 1; }
  echo "$i $k $now"
done
