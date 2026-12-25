"""The middle of the pilot's touch window, from `dumpsys window windows`."""
import re
import sys

for part in re.split(r"\n  Window #", open(sys.argv[1]).read()):
    if "Little pilot, touch" not in part.split("\n")[0]:
        continue
    frame = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", part)
    if frame:
        left, top, right, bottom = map(int, frame.groups())
        print((left + right) // 2, (top + bottom) // 2)
        break
