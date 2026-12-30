# /// script
# requires-python = ">=3.10"
# dependencies = ["fonttools[woff]"]
# ///
"""Builds the website's fonts, site/fonts/*.woff2: Google Sans Flex for text, and the app's own dot and pixel lettering.

Usage: uv run tools/site_fonts.py <cache-dir>     after changing the grid fonts with tools/build_fonts.py
"""
import pathlib, sys, urllib.parse, urllib.request
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES, OUT = ROOT / "app/src/main/res/font", ROOT / "site/fonts"
FLEX = "googlesansflex/GoogleSansFlex[ROND,opsz,slnt,wdth,wght].ttf"
TEXT = [*range(0x20, 0x7F), *range(0xA0, 0x100), 0x2013, 0x2014, 0x2018, 0x2019, 0x201C, 0x201D, 0x2026, 0x00D7]

def save(font, name):
    o = subset.Options()
    o.flavor = "woff2"
    o.hinting = False
    o.layout_features = ["kern", "mark", "mkmk", "ccmp", "tnum", "liga"]
    s = subset.Subsetter(o)
    s.populate(unicodes=TEXT)
    s.subset(font)
    font.flavor = "woff2"
    OUT.mkdir(parents=True, exist_ok=True)
    font.save(OUT / name)
    print(f"{name:20} {(OUT / name).stat().st_size / 1024:5.0f} KB")

cache = pathlib.Path(sys.argv[1]) / "flex-variable.ttf"
if not cache.exists():
    urllib.request.urlretrieve("https://raw.githubusercontent.com/google/fonts/main/ofl/" + urllib.parse.quote(FLEX), cache)
save(instantiateVariableFont(TTFont(cache), dict(ROND=0, opsz=24, slnt=0, wdth=100, wght=(400, 800))), "flex.woff2")
for name in ["dot_300", "dot_600", "pixel_400", "pixel_700"]:
    save(TTFont(RES / f"f_{name}.ttf"), name.replace("_", "-") + ".woff2")
