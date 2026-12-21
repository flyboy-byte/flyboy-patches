#!/usr/bin/env python3
"""First-pass watch layout: shrink every dp and sp size in an apktool-decoded Libre 3 tree.

Usage: scale_layouts.py <decoded dir>. Resources only; no code is touched.
"""
import pathlib
import re
import sys

DP_SCALE = 0.62   # Pixel Watch is about 225 dp wide, phone layouts assume 360 dp
SP_SCALE = 0.75   # text shrinks less, so readings and alarm text stay legible
SP_MIN = 10.0
SIZE = re.compile(r'(?<=[">])(-?\d+(?:\.\d+)?)(dp|dip|sp)(?=["<])')


def scale(match):
    value, unit = float(match[1]), match[2]
    if unit == "sp":
        value = max(value * SP_SCALE, min(value, SP_MIN))
    elif abs(value) > 2:  # leave hairlines alone
        value *= DP_SCALE
    return f"{round(value, 1):g}{unit}"


def main(root):
    res = pathlib.Path(root) / "res"
    files = [*res.glob("layout*/*.xml"), *res.glob("values*/dimens.xml"), *res.glob("values*/styles.xml")]
    changed = sizes = 0
    for path in files:
        text = path.read_text(encoding="utf-8")
        new, count = SIZE.subn(scale, text)
        if new != text:
            path.write_text(new, encoding="utf-8")
            changed += 1
            sizes += count
    if not changed:
        sys.exit("no sizes found: is this an apktool-decoded APK?")
    print(f"scaled {sizes} sizes in {changed} files")


if __name__ == "__main__":
    main(sys.argv[1])
