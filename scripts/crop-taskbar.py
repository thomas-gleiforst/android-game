"""Cuts the Android taskbar (a plain band with app icons) off the bottom of tablet screenshots.

Usage: python3 scripts/crop-taskbar.py <dir-of-pngs>
The taskbar is found as the band at the bottom whose left edge is one flat colour that
differs from the app above it. Images without such a band are left alone.
"""
import glob
import sys

from PIL import Image

for path in sorted(glob.glob(sys.argv[1] + "/*.png")):
    im = Image.open(path).convert("RGB")
    w, h = im.size
    bar = im.getpixel((4, h - 1))
    top = h - 1
    while top > 0 and im.getpixel((4, top - 1)) == bar:
        top -= 1
    band = h - top
    # A taskbar is a few percent of the height; anything else is the app's own background.
    if h * 0.04 <= band <= h * 0.12:
        im.crop((0, 0, w, top)).save(path)
        print(f"{path}: cut {band}px taskbar -> {w}x{top}")
    else:
        print(f"{path}: no taskbar found, kept {w}x{h}")
