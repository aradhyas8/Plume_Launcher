#!/bin/sh
# theme-shots.sh: gate 6 of design/theme-engine-v2-plan.md (section 9). Six masked Home shots:
# light and dark, each with glass Off, Frosted and Clear. A shot is two raw frames one second apart;
# their unmasked pixels must be identical, which proves only the masked parts (the live clock, the
# Cue pill, the card art) moved. Each shot prints five sha256 region hashes: four quadrants and the
# full frame, with the masked rects zeroed.
#
#   theme-shots.sh capture DIR     take the six shots into DIR
#   theme-shots.sh set THEME GLASS set and verify one state without taking a shot (light|dark, off|frosted|clear)
#   theme-shots.sh hash DIR        print the hashes of the shots in DIR, to DIR/hashes.txt
#   theme-shots.sh compare A B     compare two directories; exit 1 unless every region matches
#
# Settings for a run: install the build under test, use one wallpaper for both themes, start on the
# Home screen. The script sets the three animation scales to 0 and puts them back afterwards. It
# changes the theme and the glass through Plume's own settings panel, so no preference is written
# by hand; the TV is left with whatever theme and glass the last shot used.

set -e
PKG=dev.plume
ACT=$PKG/.MainActivity
MASK_MARGIN=${MASK_MARGIN:-4} # 2 dp at the TV's 2x density
export MASK_MARGIN
adb=${ADB:-adb}
WORK=$(mktemp -d)
WORKW=$(cd "$WORK" && pwd -W 2>/dev/null || echo "$WORK") # adb and python3 are native: they need a C:/ path
trap 'rm -rf "$WORK"' EXIT

die() { echo "theme-shots: $*" >&2; exit 1; }
say() { echo "theme-shots: $*" >&2; }

dump() {
    $adb shell uiautomator dump /sdcard/theme-shots.xml >/dev/null 2>&1 || true
    $adb pull /sdcard/theme-shots.xml "$WORKW/ui.xml" >/dev/null 2>&1 || die "cannot read the ui dump"
}

# prints "cx cy" of the smallest node whose text or content-desc is exactly $1; fails when absent
centre() {
    python3 - "$WORKW/ui.xml" "$1" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
want = sys.argv[2]
best = None
for node in re.finditer(r"<node[^>]*>", xml):
    tag = node.group(0)
    if not any((m := re.search(r'%s="([^"]*)"' % k, tag)) and m.group(1) == want for k in ("text", "content-desc")):
        continue
    b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = (int(v) for v in b.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    if best is None or (x2 - x1) * (y2 - y1) < best[0]:
        best = ((x2 - x1) * (y2 - y1), (x1 + x2) // 2, (y1 + y2) // 2)
if best is None:
    sys.exit(1)
print(best[1], best[2])
PY
}

# true when the node with resource id $1 has a non-empty rect, i.e. it is on screen
visible() {
    python3 - "$WORKW/ui.xml" "$1" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
for node in re.finditer(r"<node[^>]*>", xml):
    tag = node.group(0)
    rid = re.search(r'resource-id="[^"]*/([^"]+)"', tag)
    if not rid or rid.group(1) != sys.argv[2]:
        continue
    b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
    if b:
        x1, y1, x2, y2 = (int(v) for v in b.groups())
        if x2 > x1 and y2 > y1:
            sys.exit(0)
sys.exit(1)
PY
}

tap_text() { # $1 = exact text or content-desc on screen
    dump
    xy=$(centre "$1") || die "\"$1\" is not on screen"
    $adb shell input tap $xy
    sleep 1
}

on_home() { # the Home screen in front and the settings panel closed
    $adb shell am start -n "$ACT" >/dev/null 2>&1 || die "cannot start $ACT"
    sleep 2
    i=0
    while [ $i -lt 5 ]; do
        dump
        visible settingsScrim || return 0
        $adb shell input keyevent KEYCODE_BACK
        sleep 1
        i=$((i + 1))
    done
    dump
    visible settingsScrim && die "the settings panel will not close"
}

panel_open() { # the settings panel in front
    # The first tap can land while Home is still drawing after an install, so the panel is opened again
    # rather than failing the run: a missed tap used to abort a twelve-minute capture.
    i=0
    while [ $i -lt 4 ]; do
        dump
        visible settingsScrim && return 0
        xy=$(centre "Plume settings" 2>/dev/null) || xy=
        [ -n "$xy" ] && $adb shell input tap $xy
        sleep 2
        i=$((i + 1))
    done
    die "the settings panel did not open"
}

to_style() { # the Style page: Theme, Glass, Open from tile
    panel_open
    if centre Theme >/dev/null 2>&1; then return 0; fi # the theme step reopened it here
    tap_text Style
    i=0
    while [ $i -lt 5 ]; do # the Style page can take a few seconds to draw on the TV
        dump
        centre Theme >/dev/null 2>&1 && return 0
        sleep 1
        i=$((i + 1))
    done
    die "the Style page is not reachable"
}

to_overview() { # the first page, where the Style row reads "Dark · Frosted"
    panel_open
    i=0
    while [ $i -lt 4 ]; do
        dump
        if centre "Home screen" >/dev/null 2>&1; then return 0; fi
        $adb shell input keyevent KEYCODE_BACK
        sleep 1
        i=$((i + 1))
    done
    die "the settings overview is not reachable"
}

summary() { # the Style row's text, "Dark · Plume Classic · Frosted", printed as "Dark · Frosted"
    dump
    python3 - "$WORKW/ui.xml" <<'PY'
import re, sys
xml = open(sys.argv[1], encoding="utf-8").read()
# The pack name sits between theme and glass since S9; older builds show only the two.
pat = re.compile(r"^(Light|Dark|Wallpaper|Auto) · (?:[^·]+ · )?(Off|Frosted|Clear)$")
for m in re.finditer(r'text="([^"]*)"', xml):
    s = pat.match(m.group(1)) # the Cue pill's "A  ·  B" never matches these words
    if s:
        print("%s · %s" % s.groups())
        break
PY
}

wait_home() { # the panel closed and the app row on screen, or die
    i=0
    while [ $i -lt 6 ]; do
        dump
        if ! visible settingsScrim && visible appRow; then return 0; fi
        $adb shell input keyevent KEYCODE_BACK
        sleep 1
        i=$((i + 1))
    done
    die "the Home screen did not come back"
}

set_state() { # $1 light|dark, $2 off|frosted|clear
    case $1 in light) opt_theme=Light ;; dark) opt_theme=Dark ;; *) die "bad theme $1" ;; esac
    case $2 in off) opt_glass=Off ;; frosted) opt_glass=Frosted ;; clear) opt_glass=Clear ;; *) die "bad glass $2" ;; esac
    # A tap can land on a neighbouring pill: the row re-renders and shifts after each selection,
    # so tapping theme and glass blind cannot converge. Change one thing per round and read the
    # panel's own summary again before the next tap.
    i=0
    got=
    while [ $i -lt 8 ]; do
        to_overview
        got=$(summary)
        [ "$got" = "$opt_theme · $opt_glass" ] && break
        cur_theme=${got%% · *}
        cur_glass=${got##* · }
        if [ "$cur_theme" != "$opt_theme" ]; then
            to_style
            sleep 1
            tap_text "$opt_theme"
            sleep 6 # the theme step calls recreate() and reopens the panel
        elif [ "$cur_glass" != "$opt_glass" ]; then
            to_style
            sleep 1
            tap_text "$opt_glass"
            sleep 2
        else
            die "the panel summary \"$got\" names no state to change"
        fi
        i=$((i + 1))
    done
    [ "$got" = "$opt_theme · $opt_glass" ] || die "asked for $opt_theme · $opt_glass, the panel says \"$got\""
    $adb shell input keyevent KEYCODE_BACK
    sleep 1
    wait_home
    sleep 2 # the wallpaper crossfade is 800 ms, the rows settle after it
}

shot() { # $1 = name
    mkdir -p "$dir/$1"
    $adb shell screencap /sdcard/theme-shots.raw
    $adb pull /sdcard/theme-shots.raw "$dir/$1/frame1.raw" >/dev/null 2>&1
    still=1
    i=0
    while [ $still -eq 1 ] && [ $i -lt 8 ]; do # glass and the wallpaper crossfade take a moment
        sleep 1
        $adb shell screencap /sdcard/theme-shots.raw
        $adb pull /sdcard/theme-shots.raw "$dir/$1/frame2.raw" >/dev/null 2>&1
        if cmp -s "$dir/$1/frame1.raw" "$dir/$1/frame2.raw"; then still=0
        else cp "$dir/$1/frame2.raw" "$dir/$1/frame1.raw"; i=$((i + 1)); fi
    done
    [ $still -eq 0 ] || die "$1 never settled: the screen kept moving for $i seconds"
    $adb exec-out screencap -p > "$dir/$1.png"
    $adb shell uiautomator dump /sdcard/theme-shots.xml >/dev/null 2>&1 || true
    $adb pull /sdcard/theme-shots.xml "$dir/$1/ui.xml" >/dev/null 2>&1 || true
    [ -s "$dir/$1/frame2.raw" ] || die "no frame for $1"
}

hashes() { # $1 = shot directory: stability check, then the five region hashes
    python3 - "$1" <<'PY'
import hashlib, os, re, sys

shot = sys.argv[1]
raw1 = open(os.path.join(shot, "frame1.raw"), "rb").read()
raw2 = open(os.path.join(shot, "frame2.raw"), "rb").read()
w, h, fmt = (int.from_bytes(raw1[i:i + 4], "little") for i in (0, 4, 8))
assert fmt == 1, "screencap format %d is not RGBA_8888" % fmt
body1, body2 = raw1[12:12 + w * h * 4], raw2[12:12 + w * h * 4]
assert body1 == body2, "%s: the two frames are not identical, the screen did not settle" % shot
px = bytearray(body1)
stride = w * 4
# The live parts only. The cards row is not masked as a whole: only the clock block and the Cue pill
# change between frames, so a card text or card geometry regression must reach the hash, not hide
# behind an over-wide mask.
ids = {"clock", "date", "weather", "featured", "cue", "cueTop", "cueArt", "cueText", "cueTitle", "cueEq"}
margin = int(os.environ.get("MASK_MARGIN", "4"))
xml = open(os.path.join(shot, "ui.xml"), encoding="utf-8").read()
rects = []
for node in re.finditer(r"<node[^>]*>", xml):
    tag = node.group(0)
    rid = re.search(r'resource-id="[^"]*/([^"]+)"', tag)
    b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
    if not rid or rid.group(1) not in ids or not b:
        continue
    x1, y1, x2, y2 = (int(v) for v in b.groups())
    rects.append((max(0, x1 - margin), max(0, y1 - margin), min(w, x2 + margin), min(h, y2 + margin)))
assert rects, "%s: no mask rects, the dump has none of the live parts" % shot
for x1, y1, x2, y2 in rects:
    if x2 > x1:
        for y in range(y1, y2):
            px[y * stride + x1 * 4:y * stride + x2 * 4] = bytes((x2 - x1) * 4)

def digest(x1, y1, x2, y2):
    m = hashlib.sha256()
    for y in range(y1, y2):
        m.update(px[y * stride + x1 * 4:y * stride + x2 * 4])
    return m.hexdigest()

mx, my = w // 2, h // 2
for name, box in (("q1", (0, 0, mx, my)), ("q2", (mx, 0, w, my)), ("q3", (0, my, mx, h)),
                  ("q4", (mx, my, w, h)), ("full", (0, 0, w, h))):
    print("%s %s" % (digest(*box), name))
PY
}

[ $# -ge 1 ] || die "usage: theme-shots.sh capture|set|hash|compare DIR [DIR]"
cmd=$1
dir=$2
case $cmd in
set) [ -n "${3:-}" ] || die "set needs a theme and a glass: light|dark off|frosted|clear" ;;
capture|hash) [ -n "$dir" ] || die "$cmd needs a directory"; mkdir -p "$dir"
    dir=$(cd "$dir" && pwd -W 2>/dev/null || echo "$dir") ;;
compare) [ -n "${3:-}" ] || die "compare needs two directories"
    dir=$(cd "$dir" && pwd -W 2>/dev/null || echo "$dir")
    dir2=$(cd "$3" && pwd -W 2>/dev/null || echo "$3") ;;
*) die "unknown command $cmd" ;;
esac

case $cmd in
set) # set and verify one state, without taking a shot: proves the driver in about a minute
    $adb get-state >/dev/null 2>&1 || die "no device"
    on_home
    set_state "$2" "$3"
    say "now in $(to_overview && summary)"
    $adb shell input keyevent KEYCODE_BACK
    ;;
capture)
    $adb get-state >/dev/null 2>&1 || die "no device"
    anim=$($adb shell settings get global animator_duration_scale | tr -d '\r')
    win=$($adb shell settings get global window_animation_scale | tr -d '\r')
    trans=$($adb shell settings get global transition_animation_scale | tr -d '\r')
    put_back() { # "null" means the TV never had a value: delete it rather than store the word
        for kv in "animator_duration_scale=$anim" "window_animation_scale=$win" "transition_animation_scale=$trans"; do
            k=${kv%%=*}; v=${kv#*=}
            if [ "$v" = null ] || [ -z "$v" ]; then $adb shell settings delete global "$k" >/dev/null 2>&1
            else $adb shell settings put global "$k" "$v"; fi
        done
        say "animation scales put back"
    }
    # The EXIT trap runs on every way out: done, die, set -e, and a signal (timeout sends TERM,
    # Ctrl-C sends INT), because the signal traps exit and so fire it. It is set before the first change.
    trap 'trap - EXIT; put_back; rm -rf "$WORK"' EXIT
    trap 'exit 130' INT
    trap 'exit 143' TERM HUP
    $adb shell settings put global animator_duration_scale 0
    $adb shell settings put global window_animation_scale 0
    $adb shell settings put global transition_animation_scale 0
    started=$(date +%s)
    on_home
    : > "$dir/hashes.txt"
    for theme in light dark; do for glass in off frosted clear; do
        name="$theme-$glass"
        say "taking $name"
        set_state "$theme" "$glass"
        shot "$name"
        # Through a file, not a pipe: `hashes | sed` would report sed's status under set -e and a
        # failed shot would be skipped in silence, with the run still claiming six shots.
        hashes "$dir/$name" > "$WORK/hashes.txt" || die "$name: the hashes failed"
        sed "s/^/$name /" "$WORK/hashes.txt" >> "$dir/hashes.txt"
    done; done
    say "took 6 shots in $(( $(date +%s) - started )) s, hashes in $dir/hashes.txt"
    cat "$dir/hashes.txt"
    ;;
hash)
    : > "$dir/hashes.txt"
    if [ -f "$dir/frame1.raw" ] && [ -f "$dir/ui.xml" ]; then
        # one shot taken by tools/home-shots.sh, so the label is the same on both sides of a compare
        hashes "$dir" | sed 's/^/shot /' >> "$dir/hashes.txt"
    else
        for d in "$dir"/*/; do
            [ -f "$d/frame1.raw" ] || continue
            hashes "${d%/}" > "$WORK/hashes.txt" || die "$(basename "$d"): the hashes failed"
            sed "s|^|$(basename "$d") |" "$WORK/hashes.txt" >> "$dir/hashes.txt"
        done
    fi
    cat "$dir/hashes.txt"
    ;;
compare)
    for f in "$dir/hashes.txt" "$dir2/hashes.txt"; do
        [ -f "$f" ] || die "$f is missing; run hash or capture first"
        n=$(wc -l < "$f" | tr -d ' ')
        [ "$n" -ge 5 ] || die "$f holds $n lines: no regions to compare, a pass here would mean nothing"
        [ $((n % 5)) -eq 0 ] || die "$f holds $n lines, not whole shots of 5 regions"
        cut -d' ' -f1 "$f" | sort -u > "$WORKW/$(basename "$(dirname "$f")").states"
    done
    cmp -s "$WORKW/$(basename "$dir").states" "$WORKW/$(basename "$dir2").states" ||
        die "the two sets cover different states"
    # When both captures recorded their theme, they must agree: two shots in different settings
    # would otherwise be reported as a rendering regression.
    if [ -f "$dir/state.txt" ] && [ -f "$dir2/state.txt" ]; then
        s1=$(cat "$dir/state.txt"); s2=$(cat "$dir2/state.txt")
        [ "$s1" = "$s2" ] || die "the captures are not in the same style: \"$s1\" against \"$s2\""
    fi
    sort "$dir/hashes.txt" > "$WORKW/a.txt"
    sort "$dir2/hashes.txt" > "$WORKW/b.txt"
    if cmp -s "$WORKW/a.txt" "$WORKW/b.txt"; then
        echo "compare: PASS, every region matches in $dir and $dir2"
        exit 0
    fi
    echo "compare: FAIL, these regions differ:"
    diff "$WORKW/a.txt" "$WORKW/b.txt" | grep -E '^[<>]' | sed 's/^/  /'
    exit 1
    ;;
esac
