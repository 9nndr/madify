#!/usr/bin/env python3
"""Print 'x y' for the centre of the first node in a uiautomator dump whose text or
content-desc contains the given string. Exit 1 when nothing matches."""
import re
import sys
import xml.etree.ElementTree as ET

want = sys.argv[1]
exact = want.startswith("=")
if exact:
    want = want[1:]
path = sys.argv[2] if len(sys.argv) > 2 else "/tmp/ui.xml"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(1)
for node in root.iter("node"):
    text = node.get("text") or ""
    desc = node.get("content-desc") or ""
    hit = (text == want) if exact else (want in text or want in desc)
    if hit:
        nums = re.findall(r"\d+", node.get("bounds") or "")
        if len(nums) < 4:
            continue
        x = (int(nums[0]) + int(nums[2])) // 2
        y = (int(nums[1]) + int(nums[3])) // 2
        print(x, y)
        sys.exit(0)
sys.exit(1)
