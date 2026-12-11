"""Reduce a focus trace to its shape, so two runs compare even when the TV's content changed.

The trace prints "n KEY id|text|desc|bounds". Live content (which apps exist, what Continue
Watching holds) moves text and bounds between runs, but the navigation contract is the same:
which group takes the focus and whether the key moves focus inside it. This prints
"n KEY group move", where group is top, apps, cards or cue and move is one of

  on    moved right inside the group
  same  took the key and did not move (a row edge)
  back  moved left inside the group
  wrap  jumped from one edge of the row to the other
  -     first time focus entered this group

usage: python3 tools/trace-shape.py design/focus-trace-s9a.txt
"""
import re
import sys

LINE = re.compile(r"^(\d+)\s+(\S+)\s+(.*)$")
BOX = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")
CUE = ("dev.plume:id/cue", "dev.plume:id/cueTop")


def group_of(rest, y1):
    rid = re.search(r"(dev\.plume:id/\w+)", rest)
    if rid and rid.group(1) in CUE:
        return "cue"
    if y1 < 200:
        return "top"
    return "cards" if y1 < 760 else "apps"


def move_of(prev, x1, width):
    if prev is None:
        return "-"
    dx = x1 - prev[0]
    if dx == 0:
        return "same"
    if abs(dx) > width * 1.5:
        return "wrap" if dx < 0 else "jump"
    return "on" if dx > 0 else "back"


last = {}
for line in open(sys.argv[1], encoding="utf-8", errors="replace"):
    m = LINE.match(line.strip())
    if not m:
        continue
    n, key, rest = m.groups()
    box = BOX.search(rest)
    if not box:
        print("%s %-5s none -" % (n, key))
        continue
    x1, y1, x2, _ = (int(v) for v in box.groups())
    group = group_of(rest, y1)
    print("%s %-5s %s %s" % (n, key, group, move_of(last.get(group), x1, max(1, x2 - x1))))
    last[group] = (x1, max(1, x2 - x1))
