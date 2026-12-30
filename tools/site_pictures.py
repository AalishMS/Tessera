# /// script
# requires-python = ">=3.10"
# dependencies = ["pillow>=11.3"]
# ///
"""Packs the sheets drawn by SiteFaces.kt for the web: renders/site/<look>/*.png to site/faces/<look>/.

Usage: uv run tools/site_pictures.py ['dots-*']    (tools/render.sh site runs it)

Dots become palette WebP, which keeps every dot sharp and is smaller than anything lossy. The rest becomes AVIF.
"""
import os, pathlib, sys
from concurrent.futures import ProcessPoolExecutor
from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC, OUT = ROOT / "renders/site", ROOT / "site/faces"
LOOKS = sys.argv[1] if len(sys.argv) > 1 else "*"

def flat(im):
    """The picture in 48 colours, with greys that are really grey: averaging leaves them slightly tinted."""
    q = im.quantize(48, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE)
    p = q.getpalette("RGBA")
    for i in range(0, len(p), 4):
        r, g, b = p[i:i + 3]
        if max(r, g, b) - min(r, g, b) < 20:
            p[i:i + 3] = [round((r + g + b) / 3)] * 3
    q.putpalette(p, "RGBA")
    return q

def pack(src):
    look = src.parent.name
    im = Image.open(src).convert("RGBA")
    dst = OUT / look / src.stem
    dst.parent.mkdir(parents=True, exist_ok=True)
    if look.startswith("dots"):
        dst = dst.with_suffix(".webp")
        flat(im).save(dst, lossless=True, method=4)
    else:
        dst = dst.with_suffix(".avif")
        im.save(dst, quality=58, speed=7, subsampling="4:4:4", max_threads=1)
    return look, dst.stat().st_size

if __name__ == "__main__":
    total = {}
    # Four at a time: the server runs hot with every core busy.
    with ProcessPoolExecutor(min(4, os.cpu_count() or 1)) as pool:
        for look, size in pool.map(pack, sorted(SRC.glob(f"{LOOKS}/*.png")), chunksize=4):
            total[look] = total.get(look, 0) + size
    for look, size in total.items():
        print(f"{look:14} {size / 1024:6.0f} KB")
    print(f"{'all':14} {sum(total.values()) / 1024:6.0f} KB")
