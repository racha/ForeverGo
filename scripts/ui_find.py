#!/usr/bin/env python3
"""Find the launcher's Play button in a `uiautomator dump` read from stdin and print its centre as "x y".

Usage: adb exec-out uiautomator dump /dev/tty | ui_find.py PACKAGE RES_DIR
The label comes from every values*/strings.xml `fw_play`, so any app language matches. Exit 1 (nothing printed) unless
exactly one enabled, clickable Play node of PACKAGE is on screen: a disabled Play, "Install", "Update" or "Working" never match.
"""
import glob
import os
import re
import sys
import xml.etree.ElementTree as ET


def labels(res):
    out = set()
    for path in glob.glob(os.path.join(res, 'values*', 'strings.xml')):
        with open(path, encoding='utf-8') as f: out.update(re.findall(r'<string name="fw_play">([^<]+)</string>', f.read()))

    return out


def find(dump, package, names):
    """Centre of the clickable node holding the label (itself or its nearest clickable ancestor), or None."""
    start, end = dump.find('<hierarchy'), dump.rfind('</hierarchy>')
    if start < 0 or end < 0: return None

    root = ET.fromstring(dump[start:end + len('</hierarchy>')])
    parent = {child: node for node in root.iter() for child in node}
    hits = set()
    for node in root.iter('node'):
        if node.get('package') != package or node.get('text') not in names: continue
        while node is not None and node.get('clickable') != 'true': node = parent.get(node)
        if node is not None and node.get('enabled') == 'true': hits.add(node)
    if len(hits) != 1: return None

    l, t, r, b = map(int, re.findall(r'\d+', hits.pop().get('bounds')))
    return (l + r) // 2, (t + b) // 2


def main(argv):
    if len(argv) != 2: return print(__doc__.strip(), file=sys.stderr) or 2

    at = find(sys.stdin.read(), argv[0], labels(argv[1]))
    if at is None: return 1

    print(*at)
    return 0


if __name__ == '__main__': sys.exit(main(sys.argv[1:]))
