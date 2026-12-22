#!/usr/bin/env python3
"""Centre of the first Qureo row in a uiautomator dump (device pixels)."""
import re
import sys

try:
    xml = open('/tmp/ui.xml', encoding='utf-8').read()
except Exception:
    sys.exit(0)

rows = []
for match in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    label = match.group(1)
    if 'Qureo' in label or 'فصول جديدة' in label:
        x1, y1, x2, y2 = (int(match.group(i)) for i in range(2, 6))
        rows.append(((y1 + y2) // 2, (x1 + x2) // 2, label[:20]))

rows.sort()
if rows:
    print(rows[0][1], rows[0][0])
