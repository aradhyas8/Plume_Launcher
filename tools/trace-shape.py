"""Compare the groups, stays and returns in two complete tools/focus-trace.sh runs."""
import re
import sys
from pathlib import Path

KEYS = ('START ' + 'RIGHT ' * 9 + 'LEFT ' * 9 + 'DOWN ' + 'RIGHT ' * 5 + 'LEFT ' * 5
        + 'DOWN UP UP UP RIGHT RIGHT RIGHT LEFT LEFT LEFT DOWN').split()
LINE = re.compile(r'(\d+) (\w+) ([^|]*)\|([^|]*)\|(.*)\|\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]')
TOP = set('wifi sourcesButton allAppsButton systemSettings launcherSettings timerButton powerButton recentsButton screensaverButton'.split())


def shape(path):
    lines = Path(path).read_text(encoding='utf-8').splitlines()
    if len(lines) != len(KEYS):
        raise ValueError(f'{path}: expected {len(KEYS)} steps, got {len(lines)}')
    bands = {}
    visits = {}
    for i, (line, expected) in enumerate(zip(lines, KEYS)):
        m = LINE.fullmatch(line)
        if not m or (int(m[1]), m[2]) != (i, expected):
            raise ValueError(f'{path}: malformed step {i}: {line}')
        rid, text, desc = m[3].rsplit('/', 1)[-1], m[4], m[5]
        if rid:
            group = 'top' if rid in TOP else rid
            item = rid
        else:
            band = m[7], m[9]
            group = f'row{bands.setdefault(band, len(bands) + 1)}'
            item = (text, desc) if text or desc else m.group(6, 7, 8, 9)
        seen = visits.setdefault(group, {})
        yield expected, group, seen.setdefault(item, len(seen) + 1)


if __name__ == '__main__':
    try:
        a, b = (list(shape(p)) for p in sys.argv[1:])
    except (OSError, ValueError) as e:
        sys.exit(f'trace-shape: {e}')
    differences = [(i, x, y) for i, (x, y) in enumerate(zip(a, b)) if x != y]
    for i, x, y in differences:
        print(f'{i}: {x} -> {y}')
    if differences:
        sys.exit(f'TRACE FAIL: {len(differences)} of {len(a)} steps differ')
    print(f'TRACE PASS: {len(a)} steps, same groups and focus moves')
