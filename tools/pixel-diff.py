"""Compare two captures pixel by pixel, masking the live parts in both.

theme-shots.sh hashes each capture with its own mask rects, so a live element that changes size by
one pixel (the Cue pill's width follows its text) leaves a 1 px column masked in one capture and not
in the other, and two identical screens report different hashes. This compares the decoded frames
over the union of both masks, which is the honest question: do the two builds draw the same pixels?

usage: python3 tools/pixel-diff.py DIR_A DIR_B
Exit 0 when every unmasked pixel matches, 1 when any differ, 2 on a bad input.
"""
import os
import re
import struct
import sys

MASK = {"clock", "date", "weather", "featured", "cue", "cueTop", "cueArt", "cueText", "cueTitle", "cueEq"}
MARGIN = 4


def load(d):
    body = open(os.path.join(d, "frame1.raw"), "rb").read()
    w, h = struct.unpack("<II", body[:8])
    head = len(body) - w * h * 4
    if head <= 0:
        raise SystemExit("pixel-diff: %s is not a raw RGBA capture" % d)
    return w, h, body[head:]


def masked(d, w, h):
    m = bytearray(w * h)
    xml = open(os.path.join(d, "ui.xml"), encoding="utf-8").read()
    for node in re.finditer(r"<node[^>]*>", xml):
        tag = node.group(0)
        rid = re.search(r'resource-id="[^"]*/([^"]+)"', tag)
        box = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', tag)
        if not rid or not box or rid.group(1) not in MASK:
            continue
        x1, y1, x2, y2 = (int(v) for v in box.groups())
        for y in range(max(0, y1 - MARGIN), min(h, y2 + MARGIN)):
            row = y * w
            for x in range(max(0, x1 - MARGIN), min(w, x2 + MARGIN)):
                m[row + x] = 1
    return m


a, b = sys.argv[1], sys.argv[2]
wa, ha, pa = load(a)
wb, hb, pb = load(b)
if (wa, ha) != (wb, hb):
    raise SystemExit("pixel-diff: the captures are not the same size")
ma, mb = masked(a, wa, ha), masked(b, wb, hb)

count = 0
x1 = y1 = 10 ** 9
x2 = y2 = -1
for i in range(wa * ha):
    if ma[i] or mb[i]:
        continue
    j = i * 4
    if pa[j:j + 3] != pb[j:j + 3]:
        count += 1
        y, x = divmod(i, wa)
        x1, x2 = min(x1, x), max(x2, x)
        y1, y2 = min(y1, y), max(y2, y)

if count == 0:
    print("pixel-diff: PASS, every unmasked pixel matches (%d pixels)" % (wa * ha))
    sys.exit(0)
print("pixel-diff: FAIL, %d of %d pixels differ (%.3f%%) in x %d..%d y %d..%d"
      % (count, wa * ha, 100.0 * count / (wa * ha), x1, x2, y1, y2))
sys.exit(1)
