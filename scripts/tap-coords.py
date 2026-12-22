#!/usr/bin/env python3
"""Finds the centre of the Qureo notification row in a uiautomator dump."""
import re
import sys

try:
    xml = open('/tmp/ui.xml', encoding='utf-8').read()
except Exception:
    sys.exit(0)

for match in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
    label = match.group(1)
    if 'Qureo' in label or 'فصول جديدة' in label:
        x1, y1, x2, y2 = (int(match.group(i)) for i in range(2, 6))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
