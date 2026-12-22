#!/usr/bin/env python3
"""Drives the app on the CI emulator through adb: finds a view by its text or id and taps it.

Usage: ui.py tap TEXT_OR_ID [--wait SECONDS]
       ui.py has TEXT [--wait SECONDS]     exits 1 when the text never shows
       ui.py shot NAME                      saves a screenshot to shots/NAME.png
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, check=False)
    return out.stdout if binary else out.stdout.decode("utf-8", "replace")


def nodes(retry=True):
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    said = adb("shell", "uiautomator", "dump", "/sdcard/ui.xml").strip()
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    if "<hierarchy" not in xml:
        print(f"  (no screen dump: {said[:160]})")
        return []
    try:
        found = list(ET.fromstring(xml[xml.index("<hierarchy"):]).iter("node"))
    except Exception:
        return []
    # The emulator's own launcher sometimes stalls at boot; its "isn't responding" box covers the app.
    if retry and any("isn't responding" in (n.get("text") or "") for n in found):
        wait = next((n for n in found if (n.get("text") or "").lower() == "wait"), None)
        if wait is not None:
            x, y = center(wait)
            adb("shell", "input", "tap", str(x), str(y))
            print("  (closed a system 'isn't responding' box)")
            time.sleep(2)
            return nodes(retry=False)
    return found


def find(label):
    """An exact match on text, id or description first; a view whose text starts with it second."""
    want = label.lower()
    found = nodes()
    if want.startswith("class:"):
        return next((n for n in found if (n.get("class") or "").lower() == want[6:]), None)
    for n in found:
        text = (n.get("text") or "").lower()
        rid = (n.get("resource-id") or "").split("/")[-1].lower()
        desc = (n.get("content-desc") or "").lower()
        if want in (text, rid, desc):
            return n
    if len(want) > 3:
        return next((n for n in found if (n.get("text") or "").lower().startswith(want)), None)
    return None


def center(node):
    a, b, c, d = map(int, re.findall(r"\d+", node.get("bounds")))
    return (a + c) // 2, (b + d) // 2


def wait_for(label, seconds):
    end = time.time() + seconds
    while True:
        n = find(label)
        if n is not None or time.time() > end:
            return n
        time.sleep(2)


def main():
    cmd, arg = sys.argv[1], sys.argv[2]
    wait = float(sys.argv[sys.argv.index("--wait") + 1]) if "--wait" in sys.argv else 10
    if cmd == "shot":
        path = f"shots/{arg}.png"
        with open(path, "wb") as f:
            f.write(adb("exec-out", "screencap", "-p", binary=True))
        texts = [n.get("text") for n in nodes() if n.get("text")]
        print(f"== {arg}: {' | '.join(texts)[:600]}")
        print("   " + adb("shell", "dumpsys activity activities | grep -m1 ResumedActivity").strip())
        try:
            # A small copy of the screen in the log, because artifacts aren't always reachable.
            from PIL import Image
            import base64, io
            img = Image.open(path).convert("RGB")
            img.thumbnail((420, 940))
            buf = io.BytesIO()
            img.save(buf, "JPEG", quality=60)
            print(f"SHOT {arg} " + base64.b64encode(buf.getvalue()).decode())
        except Exception as e:
            print(f"   (no small copy: {e})")
        return
    node = wait_for(arg, wait)
    if node is None:
        print(f"NOT FOUND: {arg}")
        sys.exit(1)
    if cmd == "tap":
        x, y = center(node)
        adb("shell", "input", "tap", str(x), str(y))
        print(f"tapped {arg} at {x},{y}")
        time.sleep(1.5)
    else:
        print(f"found: {arg}")


main()
