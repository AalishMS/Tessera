# /// script
# requires-python = ">=3.10"
# dependencies = ["fonttools[woff]"]
# ///
"""Builds the bundled static fonts, the icon fonts, FontTable.kt and IconTable.kt.

Usage: uv run tools/build_fonts.py <cache-dir> [family ...]
With family ids only those fonts are rebuilt; the tables are always written in full. "icons" is one of the ids.
Sources are the OFL families in github.com/google/fonts, Departure Mono (OFL, github.com/rektdeckard/departure-mono)
and the Apache-2.0 Material Symbols.

The dot matrix and pixel families are redrawn here on an exact grid: every source glyph is read as a bitmap, spaced
proportionally, and written back as circles or squares. That is what lets text, rings, bars and icons share one pitch.
"""
import sys, urllib.request, urllib.parse, pathlib
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
KT = ROOT / "app/src/main/java/com/aalish/tessera/core/draw"
CACHE = pathlib.Path(sys.argv[1])
ONLY = set(sys.argv[2:])
GF = "https://raw.githubusercontent.com/google/fonts/main/ofl/"
MS = "https://raw.githubusercontent.com/google/material-design-icons/master/variablefont/"

# id, label, [(folder/file, axes, weight)] in ascending weight, tracking (em) for display sizes
def var(path, weights, **axes):
    return [(path, dict(axes, wght=w), w) for w in weights]

FONTS = [
    ("flex", "Flex", var("googlesansflex/GoogleSansFlex[ROND,opsz,slnt,wdth,wght].ttf", [300, 500, 700, 900], ROND=0, opsz=36, slnt=0, wdth=100), -0.02),
    ("round", "Round", var("googlesansflex/GoogleSansFlex[ROND,opsz,slnt,wdth,wght].ttf", [300, 500, 700, 900], ROND=100, opsz=36, slnt=0, wdth=100), -0.02),
    ("swiss", "Swiss", var("intertight/InterTight[wght].ttf", [200, 400, 600, 900]), -0.03),
    ("space", "Space", var("spacegrotesk/SpaceGrotesk[wght].ttf", [300, 500, 700]), -0.03),
    ("condensed", "Condensed", var("sofiasansextracondensed/SofiaSansExtraCondensed[wght].ttf", [200, 500, 700, 900]), -0.01),
    ("wide", "Wide", var("unbounded/Unbounded[wght].ttf", [200, 400, 700, 900]), -0.03),
    ("serif", "Serif", [("instrumentserif/InstrumentSerif-Regular.ttf", None, 400)], -0.02),
    ("soft", "Soft serif", var("fraunces/Fraunces[SOFT,WONK,opsz,wght].ttf", [300, 500, 700, 900], SOFT=100, WONK=0, opsz=100), -0.02),
    ("didot", "Didot", var("bodonimoda/BodoniModa[opsz,wght].ttf", [400, 600, 900], opsz=28), -0.01),
    ("deco", "Deco", [("poiretone/PoiretOne-Regular.ttf", None, 400)], -0.02),
    ("chubby", "Chubby", [("bagelfatone/BagelFatOne-Regular.ttf", None, 400)], -0.01),
    ("mono", "Mono", var("geistmono/GeistMono[wght].ttf", [200, 400, 600, 900]), -0.04),
    ("dot", "Dot matrix", [("departure", dict(dot=0.62), 300), ("departure", dict(dot=0.86), 600), ("jersey", dict(dot=0.92), 900)], 0.0),
    ("pixel", "Pixel", [("departure", {}, 400), ("jersey", {}, 700)], 0.0),
    ("tech", "Tech", [("chakrapetch/ChakraPetch-Light.ttf", None, 300), ("chakrapetch/ChakraPetch-Medium.ttf", None, 500), ("chakrapetch/ChakraPetch-Bold.ttf", None, 700)], -0.02),
    ("hand", "Handwritten", var("caveat/Caveat[wght].ttf", [400, 700]), 0.0),
]

# Bitmap sources: url, units per cell in the source, rows a digit is tall, whether to keep the source's own spacing.
GRIDS = {
    "departure": ("https://raw.githubusercontent.com/rektdeckard/departure-mono/main/public/assets/DepartureMono-Regular.otf", 50, 8, False),
    "jersey": (None, 75, 10, True),
}
# Digits and marks redrawn for clocks: an open zero, a narrow one, and single dots in the colon.
REDRAWN = {"departure": {
    "0": [".###.", "#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."],
    "1": [".#", "##", ".#", ".#", ".#", ".#", ".#", ".#"],
    "3": [".###.", "#...#", "....#", "..##.", "....#", "....#", "#...#", ".###."],
    "4": ["...#.", "..##.", ".#.#.", ".#.#.", "#..#.", "#####", "...#.", "...#."],
    "7": ["#####", "....#", "...#.", "...#.", "..#..", "..#..", "..#..", "..#.."],
    ":": [".", ".", "#", ".", ".", "#", ".", "."],
    "\u2236": [".", ".", "#", ".", ".", "#", ".", "."],
    "\u00b0": [".#.", "#.#", ".#.", "...", "...", "...", "...", "..."],
    ".": ["#"],
}, "jersey": {
    "\u00b0": [".##.", "#..#", "#..#", ".##.", "....", "....", "....", "....", "....", "...."],
    "\u2191": ["...##...", "..####..", ".######.", "########", "...##...", "...##...", "...##...", "...##..."],
    "\u2193": ["...##...", "...##...", "...##...", "...##...", "########", ".######.", "..####..", "...##..."],
    "\u2192": ["....#...", "....##..", "#######.", "########", "#######.", "....##..", "....#...", "........"],
    "\u2190": ["...#....", "..##....", ".#######", "########", ".#######", "..##....", "...#....", "........"],
}}
DIGIT_EM = 0.72  # height of a digit in every grid font, so they sit at the same size as the outline families

ICONS = """
add add_circle remove close check check_circle radio_button_unchecked edit delete settings tune palette format_paint
colorize wallpaper opacity rounded_corner font_download text_fields widgets dashboard dashboard_customize grid_view apps
drag_handle open_in_full open_in_new arrow_back arrow_forward arrow_upward arrow_downward chevron_left chevron_right expand_more
expand_less more_vert more_horiz search mic photo_camera image photo_library add_photo_alternate refresh sync undo redo restart_alt
schedule alarm timer hourglass_top hourglass_bottom av_timer more_time event calendar_month calendar_today today date_range
celebration cake flight favorite star flag school work home fitness_center directions_run directions_walk footprint
local_fire_department water_drop water_full local_drink self_improvement bedtime menu_book book_2 code brush piano sports_esports
restaurant eco savings medication pill smoke_free pets psychology mood sentiment_satisfied
sunny partly_cloudy_day partly_cloudy_night cloud foggy rainy weather_snowy thunderstorm clear_night air humidity_percentage
thermostat device_thermostat wb_twilight wb_sunny dark_mode light_mode contrast routine moon_stars umbrella visibility compress
humidity_mid explore navigation near_me location_on my_location add_location public travel_explore language
battery_full battery_charging_full battery_0_bar battery_horiz_075 bolt charger power memory memory_alt storage hard_drive sd_card
speed monitoring show_chart bar_chart smartphone phone_android wifi signal_cellular_alt bluetooth flashlight_on flashlight_off
volume_up volume_down volume_off vibration notifications notifications_off do_not_disturb_on airplanemode_active brightness_6 brightness_high screen_rotation
rotate_right location_off nfc hotspot_tethering data_usage
play_arrow pause skip_next skip_previous music_note album graphic_eq headphones queue_music repeat shuffle fast_forward replay_10 forward_10
note sticky_note_2 notes checklist task_alt list_alt lightbulb format_quote push_pin label bookmark history
call mail chat sms contacts person group send link qr_code_scanner calculate translate map shopping_cart shopping_bag payments credit_card
trending_up trending_down exposure casino toggle_on lock lock_open key shield info help warning error download upload share save
content_copy auto_awesome magic_button blur_on gradient texture format_size line_weight interests category star_shine square circle
hexagon pentagon change_history crop crop_square aspect_ratio fit_screen align_horizontal_left align_horizontal_center align_horizontal_right
visibility_off exit_to_app keyboard mouse tv laptop_mac watch earbuds local_cafe coffee local_bar bakery_dining directions_car directions_bus
train pedal_bike hiking beach_access park forest hotel movie theaters videocam podcasts radio newspaper rss_feed
swipe touch_app ads_click bed alarm_on alarm_add stop stop_circle play_circle pause_circle timer_pause timer_off spa stress_management
nightlight north_east south_west swap_vert reorder filter_alt sort format_bold format_italic
""".split()

UNI = list(range(0x20, 0x180)) + [0x2BC, 0x2C6, 0x2DC, 0x2010, 0x2011, 0x2012, 0x2013, 0x2014, 0x2018, 0x2019, 0x201A, 0x201C, 0x201D, 0x201E,
       0x2022, 0x2026, 0x2032, 0x2033, 0x2039, 0x203A, 0x20AC, 0x20B9, 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212, 0x2215, 0x2236, 0x2248, 0x2264, 0x2265]

def fetch(base, path):
    dst = CACHE / path.replace("/", "__")
    if not dst.exists():
        dst.parent.mkdir(parents=True, exist_ok=True)
        urllib.request.urlretrieve(base + urllib.parse.quote(path), dst)
    return dst

def do_subset(font, unicodes, drop_layout=False):
    o = subset.Options()
    o.layout_features = [] if drop_layout else ["kern", "mark", "mkmk", "liga", "tnum", "zero", "ccmp", "locl", "case"]
    o.name_IDs = [1, 2, 4, 6]
    o.hinting = False
    o.notdef_outline = True
    s = subset.Subsetter(o)
    s.populate(unicodes=unicodes)
    s.subset(font)
    return font

def clamp_axes(font, axes):
    have = {a.axisTag: a for a in font["fvar"].axes}
    return {k: max(have[k].minValue, min(have[k].maxValue, v)) for k, v in axes.items() if k in have}

def cells_of(glyphset, name, cell):
    """The grid cells a glyph covers, as {(column, row)} with row 0 on the baseline."""
    pen = DecomposingRecordingPen(glyphset)
    glyphset[name].draw(pen)
    polys, cur = [], []
    for op, a in pen.value:
        if op == "moveTo": cur = [a[0]]
        elif op == "lineTo": cur.append(a[0])
        elif op in ("closePath", "endPath"): polys.append(cur)
        else: raise ValueError(f"{name} is not drawn on a grid")
    if not polys: return set()
    xs = [x for p in polys for x, _ in p]; ys = [y for p in polys for _, y in p]
    out = set()
    for i in range(int(min(xs) // cell), int(max(xs) // cell) + 1):
        for j in range(int(min(ys) // cell), int(max(ys) // cell) + 1):
            x, y, wind = (i + 0.5) * cell, (j + 0.5) * cell, 0
            for p in polys:
                for (x0, y0), (x1, y1) in zip(p, p[1:] + p[:1]):
                    if (y0 <= y) != (y1 <= y) and x0 + (y - y0) * (x1 - x0) / (y1 - y0) > x: wind += 1 if y1 > y0 else -1
            if wind: out.add((i, j))
    return out

def grid_font(src, axes, name):
    """Rebuilds a bitmap font with one circle or square per cell. Returns the cell size in em."""
    url, unit, tall, keep = GRIDS[src]
    if url:
        path = CACHE / (src + ".otf")
        if not path.exists(): urllib.request.urlretrieve(url, path)
    else: path = fetch(GF, "jersey10/Jersey10-Regular.ttf")
    f = TTFont(path)
    gs, cmap = f.getGlyphSet(), f.getBestCmap()
    cell = round(DIGIT_EM * 1000 / tall)
    dot = axes.get("dot")
    order, glyphs, widths, chars = [".notdef"], {}, {".notdef": (cell * 5, 0)}, {}
    glyphs[".notdef"] = TTGlyphPen(None).glyph()
    if dot:
        # Eight curve points with none on the curve is TrueType's shortest good circle. Glyphs refer to it by position.
        pen, r = TTGlyphPen(None), dot * cell / 2
        k, m = r * 1.0, r * 0.41421356
        c = cell / 2
        pen.qCurveTo(*[(round(c + x), round(c + y)) for x, y in ((-m, k), (m, k), (k, m), (k, -m), (m, -k), (-m, -k), (-k, -m), (-k, m))], None)
        pen.closePath()
        order.append("dot"); glyphs["dot"] = pen.glyph(); widths["dot"] = (cell, 0)
    redrawn = REDRAWN.get(src, {})
    for u in UNI:
        if u not in cmap and chr(u) not in REDRAWN.get(src, {}): continue
        g, ch = f"u{u:04X}", chr(u)
        adv = None
        if ch in redrawn:
            rows = redrawn[ch]
            cells = {(x, len(rows) - 1 - y) for y, row in enumerate(rows) for x, v in enumerate(row) if v == "#"}
            adv = len(rows[0]) + 1
        else:
            cells = cells_of(gs, cmap[u], unit)
            if keep: adv = round(gs[cmap[u]].width / unit)
            elif cells:
                left = min(x for x, _ in cells)
                cells = {(x - left, y) for x, y in cells}
                adv = max(x for x, _ in cells) + 2
            else: adv = 3
        pen = TTGlyphPen(glyphs if dot else None)
        if dot:
            for x, y in sorted(cells): pen.addComponent("dot", (1, 0, 0, 1, x * cell, y * cell))
        else:
            # Runs along each row, so neighbours in a row are one piece.
            for x, y in sorted(cells):
                if (x - 1, y) in cells: continue
                e = x
                while (e, y) in cells: e += 1
                pen.moveTo((x * cell, y * cell)); pen.lineTo((x * cell, (y + 1) * cell)); pen.lineTo((e * cell, (y + 1) * cell)); pen.lineTo((e * cell, y * cell)); pen.closePath()
        order.append(g); glyphs[g] = pen.glyph(); widths[g] = (adv * cell, 0); chars[u] = g
    b = FontBuilder(1000, isTTF=True)
    b.setupGlyphOrder(order); b.setupCharacterMap(chars); b.setupGlyf(glyphs)
    glyf = b.font["glyf"]
    b.setupHorizontalMetrics({g: (w, getattr(glyf[g], "xMin", 0) or 0) for g, (w, _) in widths.items()})
    b.setupHorizontalHeader(ascent=950, descent=-250)
    fam = name.replace("_", "-")
    b.setupNameTable(dict(familyName=fam, styleName="Regular", fullName=fam, psName=fam)); b.setupOS2(sTypoAscender=950, sTypoDescender=-250, usWinAscent=1000, usWinDescent=300); b.setupPost()
    b.font["head"].created = b.font["head"].modified = 0
    b.save(RES / "font" / f"{name}.ttf")
    return cell / 1000

def main():
    (RES / "font").mkdir(parents=True, exist_ok=True)
    KT.mkdir(parents=True, exist_ok=True)
    for p in (RES / "font").glob("f_*.ttf"):
        if not ONLY or p.stem.split("_")[1] in ONLY: p.unlink()
    CACHE.mkdir(parents=True, exist_ok=True)
    rows = []
    for fid, label, files, track in FONTS:
        faces = []
        for path, axes, w in files:
            if path in GRIDS:
                name = f"f_{fid}_{w}"
                faces.append((w, name, grid_font(path, axes, name)))
                continue
            if ONLY and fid not in ONLY:
                faces.append((w, f"f_{fid}_{w}", 0))
                continue
            f = TTFont(fetch(GF, path))
            if axes: f = instantiateVariableFont(f, clamp_axes(f, axes))
            do_subset(f, UNI)
            name = f"f_{fid}_{w}"
            for rec in f["name"].names:
                if rec.nameID in (1, 4, 6): rec.string = name.replace("_", "-")
            f.save(RES / "font" / f"{name}.ttf")
            faces.append((w, name, 0))
            print(name, (RES / "font" / f"{name}.ttf").stat().st_size)
        rows.append((fid, label, track, faces))

    src = "MaterialSymbolsRounded[FILL,GRAD,opsz,wght]"
    cps = dict(l.split() for l in fetch(MS, src + ".codepoints").read_text().splitlines())
    names = sorted(set(ICONS))
    missing = [n for n in names if n not in cps]
    if missing: print("missing icons:", missing)
    names = [n for n in names if n in cps]
    for tag, fill in (("line", 0), ("fill", 1)) if not ONLY or "icons" in ONLY else ():
        f = TTFont(fetch(MS, src + ".ttf"))
        f = do_subset(f, [int(cps[n], 16) for n in names], drop_layout=True)
        f = instantiateVariableFont(f, dict(FILL=fill, GRAD=0, opsz=24, wght=500))
        f.save(RES / "font" / f"f_icons_{tag}.ttf")
        print("icons", tag, (RES / "font" / f"f_icons_{tag}.ttf").stat().st_size)

    k = ["// Generated by tools/build_fonts.py. Do not edit.", "package com.aalish.tessera.core.draw", "", "import com.aalish.tessera.R", "",
         "/** One static weight of a bundled font. [cell] is the size of one dot or pixel in em, 0 for ordinary outlines. */",
         "class FontFace(val weight: Int, val font: Int, val cell: Float = 0f)", "",
         "/** A bundled font family. [tracking] is the letter spacing in em used at display sizes. */",
         "class FontFamilyDef(val id: String, val label: String, val tracking: Float, val faces: List<FontFace>)", "",
         "val FONT_TABLE: List<FontFamilyDef> = listOf("]
    for fid, label, track, faces in rows:
        k.append(f'    FontFamilyDef("{fid}", "{label}", {track}f, listOf(')
        for w, n, cell in faces:
            k.append(f"        FontFace({w}, R.font.{n}{f', {cell}f' if cell else ''}),")
        k.append("    )),")
    k.append(")")
    (KT / "FontTable.kt").write_text("\n".join(k) + "\n")
    k = ["// Generated by tools/build_fonts.py. Do not edit.", "package com.aalish.tessera.core.draw", "",
         "/** Material Symbols Rounded names bundled in f_icons_line / f_icons_fill, mapped to codepoints. */",
         "val ICON_CODEPOINTS: Map<String, Int> = hashMapOf("]
    k += [f'    "{n}" to 0x{cps[n]},' for n in names] + [")"]
    (KT / "IconTable.kt").write_text("\n".join(k) + "\n")

main()
