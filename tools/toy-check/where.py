"""The middle of the pilot's touch window, from `dumpsys window windows`: the small one that takes touches."""
import re
import sys

text = open(sys.argv[1]).read()
best = None
for part in re.split(r"\n  Window #", text):
    if sys.argv[2] not in part.split("\n")[0] or "NOT_TOUCH_MODAL" not in part or "NOT_TOUCHABLE" in part.replace("NOT_TOUCH_MODAL", ""):
        continue
    frame = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", part)
    if not frame:
        continue
    left, top, right, bottom = map(int, frame.groups())
    size = (right - left) * (bottom - top)
    # The bar is wide and low; the pilot's window is higher than it is wide.
    if bottom - top > right - left and (best is None or size < best[0]):
        best = (size, (left + right) // 2, (top + bottom) // 2)
if best:
    print(best[1], best[2])
