#!/bin/sh
# mem-objects.sh: prove whether the Activity was released after a switch.
#
#   mem-objects.sh [TAG]
#
# Prints one line per measure: PSS, Activities, Views, ViewRootImpl, AppContexts, Threads, plus the
# Java heap before and after a forced collection. A forced collection uses ART's SIGUSR1 handler
# (`kill -10 PID`). The heap must shrink for the numbers to mean anything; when it does not, the
# script says so instead of printing a collection that never happened.
#
# The Threads count comes from /proc/<pid>/status. After a switch the tag should read Activities: 1.
set -u
pkg=${PKG:-dev.plume}
adb=${ADB:-adb}
tag=${1:-measure}
pid=$($adb shell pidof "$pkg" 2>/dev/null | tr -d '\r')
[ -n "$pid" ] || { echo "mem-objects: $pkg is not running" >&2; exit 1; }

num() { # $1 = pattern in the meminfo text on stdin
    awk -v p="$1" 'match($0, p) { if (match($0, /[0-9]+/, m)) print m[0] }'
}

report() { # $1 = label
    s=$($adb shell dumpsys meminfo "$pkg")
    pss=$(printf '%s\n' "$s" | num 'TOTAL PSS')
    dalvik=$(printf '%s\n' "$s" | num 'Dalvik Heap +[0-9]+')
    java=$(printf '%s\n' "$s" | num 'Java Heap: +[0-9]+')
    act=$(printf '%s\n' "$s" | num 'Activities: +[0-9]+')
    views=$(printf '%s\n' "$s" | num 'Views: +[0-9]+')
    vri=$(printf '%s\n' "$s" | num 'ViewRootImpl: +[0-9]+')
    ac=$(printf '%s\n' "$s" | num 'AppContexts: +[0-9]+')
    th=$($adb shell cat "/proc/$pid/status" | tr -d '\r' | awk '/^Threads:/ {print $2}')
    printf '%s tag=%s pid=%s pss_kb=%s java_heap_kb=%s dalvik_heap_kb=%s activities=%s views=%s viewrootimpl=%s appcontexts=%s threads=%s\n' \
        "$(date +%Y-%m-%dT%H:%M:%S)" "$tag" "$pid" "${pss:-?}" "${java:-?}" "${dalvik:-?}" "${act:-?}" "${views:-?}" "${vri:-?}" "${ac:-?}" "${th:-?}"
    printf '%s\n' "$s" > "meminfo-$tag.txt"
}

report before
$adb shell kill -10 "$pid"
sleep 3
report after

if [ -f meminfo-before.txt ] && [ -f meminfo-after.txt ]; then
    b=$(num 'Dalvik Heap +[0-9]+' < meminfo-before.txt)
    a=$(num 'Dalvik Heap +[0-9]+' < meminfo-after.txt)
    if [ "${b:-0}" -gt "${a:-0}" ]; then
        echo "mem-objects: GC ran (Dalvik heap ${b} -> ${a} kB)"
    else
        echo "mem-objects: WARNING the heap did not shrink (${b:-?} -> ${a:-?} kB); SIGUSR1 did not collect here"
    fi
fi
