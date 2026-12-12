"""Compare the Home geometry of two uiautomator dumps: id -> bounds, one line each, sorted.

usage: python3 tools/home-geometry.py a/ui.xml b/ui.xml
Prints PASS when every compared id keeps its exact rect, else the differing lines.

Text is ignored (the clock ticks) and the Cue pill is not compared: its width follows the title it
is showing, so a different track between two runs moves it by a pixel or two. tools/pixel-diff.py
masks the same ids, so nothing is lost by leaving them out here.
"""
import re
import sys

LIVE = {"cue", "cueTop", "cueArt", "cueText", "cueTitle", "cueEq"}


def rects(path):
    xml = open(path, encoding="utf-8").read()
    out = {}
    for node in re.finditer(r"<node[^>]*>", xml):
        tag = node.group(0)
        rid = re.search(r'resource-id="[^"]*/([^"]+)"', tag)
        b = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
        if not rid or not b or rid.group(1) in LIVE:
            continue
        key = rid.group(1)
        # the same id can repeat: keep every rect
        out.setdefault(key, []).append(tuple(int(v) for v in b.groups()))
        out[key] = sorted(out[key])
    return out


a = rects(sys.argv[1])
b = rects(sys.argv[2])
bad = 0
for key in sorted(set(a) | set(b)):
    if a.get(key) != b.get(key):
        print("%-16s %s -> %s" % (key, a.get(key), b.get(key)))
        bad += 1
if bad:
    print("GEOMETRY FAIL: %d ids differ" % bad)
    sys.exit(1)
print("GEOMETRY PASS: %d ids, every rect identical" % len(a))
