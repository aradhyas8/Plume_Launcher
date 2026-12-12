#!/bin/sh
# mem-objects.sh: prove whether the Activity was released after a switch.
#
#   mem-objects.sh [TAG]
#
# Prints one line per measure: PSS, Activities, Views, ViewRootImpl, AppContexts, Threads, plus the
# Java heap before and after. The forced collection uses ART's SIGUSR1 handler (`kill -10 PID`).
# `adb shell` runs as the shell user, which cannot signal an app's process, and `am dumpheap` needs a
# debuggable app for the same reason, so on a release build both are refused: the script then says so
# and the counts are after a settle, never a collection that did not happen.
#
# The Threads count comes from /proc/<pid>/status. After a switch the tag should read Activities: 1.
set -u
pkg=${PKG:-dev.plume}
adb=${ADB:-adb}
tag=${1:-measure}
pid=$($adb shell pidof "$pkg" 2>/dev/null | tr -d '\r')
[ -n "$pid" ] || { echo "mem-objects: $pkg is not running" >&2; exit 1; }

# dumpsys meminfo puts two counts on one line (`Views: N   ViewRootImpl: M`). Each field is read from
# its own label onwards; taking the first number on the line reports the neighbour's count.
field() { # $1 = label in the meminfo text read on stdin; prints that label's number, or nothing
    # The colon is optional: meminfo writes "Java Heap:" but "Dalvik Heap   9954".
    sed -n "s/.*[^A-Za-z]$1:\{0,1\}[[:space:]]*\([0-9][0-9]*\).*/\1/p" | head -1
}

dalvik_now() { # the Dalvik heap, read on its own so a "before" and an "after" are the same measure
    $adb shell dumpsys meminfo "$pkg" | field 'Dalvik Heap'
}

report() { # $1 = label
    s=$($adb shell dumpsys meminfo "$pkg" | tr -d '\r')
    pss=$(printf '%s\n' "$s" | field 'TOTAL PSS')
    java=$(printf '%s\n' "$s" | field 'Java Heap')
    dalvik=$(printf '%s\n' "$s" | field 'Dalvik Heap')
    act=$(printf '%s\n' "$s" | field 'Activities')
    views=$(printf '%s\n' "$s" | field 'Views')
    vri=$(printf '%s\n' "$s" | field 'ViewRootImpl')
    ac=$(printf '%s\n' "$s" | field 'AppContexts')
    th=$($adb shell cat "/proc/$pid/status" | tr -d '\r' | sed -n 's/^Threads:[[:space:]]*\([0-9][0-9]*\).*/\1/p')
    printf '%s tag=%s pid=%s pss_kb=%s java_heap_kb=%s dalvik_heap_kb=%s activities=%s views=%s viewrootimpl=%s appcontexts=%s threads=%s\n' \
        "$(date +%Y-%m-%dT%H:%M:%S)" "$tag" "$pid" "${pss:-?}" "${java:-?}" "${dalvik:-?}" "${act:-?}" "${views:-?}" "${vri:-?}" "${ac:-?}" "${th:-?}"
    printf '%s\n' "$s" > "meminfo-$tag.txt"
}

before=$(dalvik_now)
report before
signal=$($adb shell kill -10 "$pid" 2>&1 | tr -d '\r')
sleep 3
report after
after=$(dalvik_now)

case $signal in
    "") echo "mem-objects: WARNING kill -10 answered with no output; that is not proof of a collection" ;;
    *)  echo "mem-objects: NO FORCED COLLECTION on this build: $signal"
        echo "mem-objects: the counts above are after a 3 s settle, not after a collection" ;;
esac
if [ -n "${before:-}" ] && [ -n "${after:-}" ] && [ "${before:-0}" -gt "${after:-0}" ]; then
    echo "mem-objects: the Dalvik heap fell ${before} -> ${after} kB without the signal; that is not a forced collection"
fi
