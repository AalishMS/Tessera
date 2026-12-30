# /// script
# requires-python = ">=3.10"
# dependencies = ["pillow"]
# ///
"""Fetches, crops and encodes the built-in photo collection.

    uv run tools/fetch_photos.py ~/.cache/tessera-photos            # everything
    uv run tools/fetch_photos.py ~/.cache/tessera-photos dune moon  # only these
    uv run tools/fetch_photos.py ~/.cache/tessera-photos --sheet /tmp/sheet.jpg   # and a contact sheet of the crops

Writes app/src/main/assets/photos/<id>.webp, core/data/PhotoTable.kt and docs/PHOTOS.md. Originals are kept in the
cache folder. Only CC0, public domain and Unsplash-licensed pictures belong here; see docs/PHOTOS.md.
"""
import io
import sys
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets/photos"
SHORT = 1000
QUALITY = 80

UNSPLASH = "Unsplash License"
PD = "Public domain (NASA)"
CC0 = "CC0 (The Met Open Access)"


def unsplash(n, w, h, page):
    # Lorem Picsum mirrors these Unsplash photos under stable numbers. Ask for a size a little above what we keep.
    k = min(1.0, 1500 / min(w, h))
    return f"https://picsum.photos/id/{n}/{round(w * k)}/{round(h * k)}.jpg", f"https://unsplash.com/photos/{page}", UNSPLASH


def nasa(i, size="large"):
    return f"https://images-assets.nasa.gov/image/{i}/{i}~{size}.jpg", f"https://images.nasa.gov/details/{i}", PD


def met(path, obj):
    return f"https://images.metmuseum.org/CRDImages/{path}.jpg", f"https://www.metmuseum.org/art/collection/search/{obj}", CC0


# id, title, author, (file, page, licence), crop, focus. Order is the order in the picker.
# crop: left, top, right, bottom as fractions of the original, to trim paper margins. None keeps all of it.
# focus: the point of the cropped picture a widget keeps in view when it has to cut, as fractions of width and height.
PHOTOS = [
    ("dune", "Dune ridge", "Fabio Rose", unsplash(261, 2200, 1650, "HJSIZsC4te8"), None, (0.53, 0.2)),
    ("pines", "Pines in fog", "Jay Mantri", unsplash(634, 2200, 1467, "TFyi0QOx08c"), None, (0.45, 0.6)),
    ("earth", "Crescent Earth beyond the Moon", "NASA, Artemis II crew", nasa("art002e009286"), None, (0.72, 0.46)),
    ("fuji", "South Wind, Clear Sky", "Katsushika Hokusai", met("as/original/DP140971", 57007), (0.035, 0.045, 0.965, 0.96), (0.76, 0.42)),
    ("lily", "Calla lily", "Marta Pawlik", unsplash(738, 2005, 3000, "yqmlajPxR3Y"), None, (0.76, 0.52)),
    ("stairs", "Stairwell", "Todd Quackenbush", unsplash(954, 5000, 3280, "JJB_K8aCPU4"), None, (0.5, 0.36)),
    ("wave", "Breaking wave", "Tim Marshall", unsplash(1041, 5000, 2813, "yEOCA6oiVqg"), None, (0.33, 0.36)),
    ("cat", "Cat, up close", "Ryan Mcguire", unsplash(40, 4106, 2806, "N-1XGL54pQg"), None, (0.51, 0.58)),
    ("leaves", "Spiraea aruncus", "Anna Atkins", met("ph/original/DP-510-024", 285421), (0.06, 0.035, 0.95, 0.97), (0.5, 0.45)),
    ("concrete", "White concrete", "Carl Nenzen Loven", unsplash(942, 5000, 3333, "busqfOj6i80"), None, (0.5, 0.42)),
    ("umbrella", "Red umbrella", "Gabriel Santiago", unsplash(797, 5000, 3333, "1vYkQVDWXl0"), None, (0.42, 0.62)),
    ("birds", "Birds overhead", "Fré Sonneveld", unsplash(258, 4608, 3072, "liiqOto_Dw8"), None, (0.62, 0.4)),
    ("peak", "Peak at blue hour", "Lee Roylland", unsplash(684, 3872, 2178, "dfZbts6B4yw"), (0, 0, 0.82, 0.87), (0.25, 0.45)),
    ("moon", "Full Moon", "NASA, Apollo 11 crew", nasa("as11-44-6667", "medium"), None, (0.5, 0.46)),
    ("shower", "Sudden Shower over Shin-Ohashi Bridge", "Utagawa Hiroshige", met("as/original/DP130156", 55433), (0.09, 0.06, 0.92, 0.93), (0.5, 0.62)),
    ("sea", "Sea marker", "Billy Lam", unsplash(302, 1728, 1080, "O3rmGgNYLKo"), None, (0.63, 0.62)),
    ("road", "Desert road", "Fré Sonneveld", unsplash(314, 4608, 3072, "1rZcfdsjoR4"), None, (0.44, 0.5)),
    ("deer", "Deer in morning mist", "Paul Earle", unsplash(943, 3000, 2002, "l98YXp1X8dA"), None, (0.47, 0.5)),
]


def fetch(url, to):
    if not to.exists():
        req = urllib.request.Request(url, headers={"User-Agent": "photo-fetch/1.0"})
        with urllib.request.urlopen(req, timeout=60) as r:
            data = r.read()
        Image.open(io.BytesIO(data)).verify()
        to.write_bytes(data)
    return to


def make(entry, cache):
    pid, _, _, (url, _, _), crop, focus = entry
    l, t, r, b = crop or (0, 0, 1, 1)
    im = Image.open(fetch(url, cache / f"{pid}.jpg")).convert("RGB")
    im = im.crop((round(l * im.width), round(t * im.height), round(r * im.width), round(b * im.height)))
    k = SHORT / min(im.size)
    if k < 1:
        im = im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS)
    im.save(ASSETS / f"{pid}.webp", quality=QUALITY, method=6)
    return pid, im, focus


def cover(im, focus, w, h):
    # The same rule as PhotoLibrary.place in the app.
    k = max(w / im.width, h / im.height)
    im = im.resize((max(w, round(im.width * k)), max(h, round(im.height * k))), Image.LANCZOS)
    x = min(max(round(im.width * focus[0] - w / 2), 0), im.width - w)
    y = min(max(round(im.height * focus[1] - h / 2), 0), im.height - h)
    return im.crop((x, y, x + w, y + h))


def sheet(done, to):
    # Each picture the way widgets will cut it: square, 2:1 and 1:2.
    cw, ch, cols = 450, 330, 4
    rows = -(-len(done) // cols)
    out = Image.new("RGB", (cw * cols, ch * rows), (236, 234, 230))
    d = ImageDraw.Draw(out)
    for i, (pid, im, focus) in enumerate(done):
        x, y = i % cols * cw + 8, i // cols * ch + 8
        out.paste(cover(im, focus, 150, 150), (x, y))
        out.paste(cover(im, focus, 280, 140), (x, y + 158))
        out.paste(cover(im, focus, 145, 290), (x + 288, y))
        d.text((x + 156, y), pid, fill=(20, 20, 20))
    out.save(to, quality=90)


def kt(s):
    return s.replace("\\", "\\\\").replace('"', '\\"')


def main():
    args = sys.argv[1:]
    out = None
    if "--sheet" in args:
        i = args.index("--sheet")
        out = args[i + 1]
        del args[i:i + 2]
    if not args:
        sys.exit(__doc__)
    cache = Path(args[0]).expanduser() / "originals"
    cache.mkdir(parents=True, exist_ok=True)
    ASSETS.mkdir(parents=True, exist_ok=True)
    todo = [p for p in PHOTOS if not args[1:] or p[0] in args[1:]]
    with ThreadPoolExecutor(6) as ex:
        done = list(ex.map(lambda e: make(e, cache), todo))
    keep = {p[0] for p in PHOTOS}
    for f in ASSETS.glob("*.webp"):
        if f.stem not in keep:
            f.unlink()

    lines = "".join(f'    BuiltIn("{i}", "{kt(t)}", "{kt(a)}", "{src[1]}", "{src[2]}", {f[0]}f, {f[1]}f),\n' for i, t, a, src, _, f in PHOTOS)
    (ROOT / "app/src/main/java/com/aalish/tessera/core/data/PhotoTable.kt").write_text(
        "// Generated by tools/fetch_photos.py. Do not edit.\npackage com.aalish.tessera.core.data\n\n"
        "internal val PHOTO_TABLE = listOf(\n" + lines + ")\n")
    table = "".join(f"| `{i}` | {t} | {a} | [{src[1].split('/')[2]}]({src[1]}) | {src[2]} |\n" for i, t, a, src, _, _ in PHOTOS)
    (ROOT / "docs/PHOTOS.md").write_text(DOC + table)

    if out:
        sheet(done, out)
    sizes = sorted(((ASSETS / f"{p[0]}.webp").stat().st_size // 1024, p[0]) for p in PHOTOS if (ASSETS / f"{p[0]}.webp").exists())
    print(", ".join(f"{i} {k}K" for k, i in sizes), f"\ntotal {sum(k for k, _ in sizes)} KB")


DOC = """# Built-in photos

The pictures that ship with the app, in `app/src/main/assets/photos/<id>.webp`. A widget stores one as `builtin:<id>`.

This file, `core/data/PhotoTable.kt` and the pictures are written by `tools/fetch_photos.py`; change the list there and
run it again. Do not edit them by hand.

## What may go in

Only CC0, public domain, or the Unsplash or Pexels licence. No recognisable people. Check a picture cropped square, 2:1
and 1:2 before adding it, because widgets crop to fill (`--sheet` draws all three).

- [Unsplash License](https://unsplash.com/license): free to use and change, credit not required. Pictures may not be
  sold as they are or collected into a competing photo service. The files come from [Lorem Picsum](https://picsum.photos),
  which mirrors Unsplash.
  Each page below was opened on 30 December 2026 and said "Free to use under the Unsplash License". Photos whose page
  had gone were left out, so check the page before adding one.
- NASA pictures are [not under copyright](https://www.nasa.gov/nasa-brand-center/images-and-media/) in the United States.
  They must not suggest that NASA endorses the app.
- The Met releases photographs of its public-domain works under [CC0](https://www.metmuseum.org/hubs/open-access).

The pictures are cropped and resized. Nothing else is changed.

## Credits

| Id | Title | Author | Source | Licence |
| --- | --- | --- | --- | --- |
"""

if __name__ == "__main__":
    main()
