# /// script
# requires-python = ">=3.10"
# dependencies = ["fonttools[woff]"]
# ///
"""Builds the bundled static fonts, the icon fonts, the per-font TextClock layouts and FontTable.kt.

Usage: uv run tools/build_fonts.py <cache-dir>
Sources are the OFL families in github.com/google/fonts and the Apache-2.0 Material Symbols.
"""
import sys, urllib.request, urllib.parse, pathlib
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset

ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
KT = ROOT / "app/src/main/java/com/aalish/tessera/core/draw"
CACHE = pathlib.Path(sys.argv[1])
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
    ("dot", "Dot matrix", var("doto/Doto[ROND,wght].ttf", [500, 700, 900], ROND=100), -0.05),
    ("pixel", "Pixel", var("pixelifysans/PixelifySans[wght].ttf", [400, 700]), -0.01),
    ("tech", "Tech", [("chakrapetch/ChakraPetch-Light.ttf", None, 300), ("chakrapetch/ChakraPetch-Medium.ttf", None, 500), ("chakrapetch/ChakraPetch-Bold.ttf", None, 700)], -0.02),
    ("hand", "Handwritten", var("caveat/Caveat[wght].ttf", [400, 700]), 0.0),
]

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

def main():
    (RES / "font").mkdir(parents=True, exist_ok=True)
    (RES / "layout").mkdir(parents=True, exist_ok=True)
    KT.mkdir(parents=True, exist_ok=True)
    for p in (RES / "font").glob("f_*.ttf"): p.unlink()
    for p in (RES / "layout").glob("tc_*.xml"): p.unlink()
    rows = []
    for fid, label, files, track in FONTS:
        faces = []
        for path, axes, w in files:
            f = TTFont(fetch(GF, path))
            if axes: f = instantiateVariableFont(f, clamp_axes(f, axes))
            do_subset(f, UNI)
            name = f"f_{fid}_{w}"
            for rec in f["name"].names:
                if rec.nameID in (1, 4, 6): rec.string = name.replace("_", "-")
            f.save(RES / "font" / f"{name}.ttf")
            for shadow in (False, True):
                sh = '\n    android:shadowColor="#73000000"\n    android:shadowDy="1.5"\n    android:shadowRadius="10"' if shadow else ""
                for tag, pre in (("TextClock", "tc"), ("Chronometer", "ch")):
                    (RES / "layout" / f"{pre}_{fid}_{w}{'_s' if shadow else ''}.xml").write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by tools/build_fonts.py -->
<{tag} xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/live_text"
    android:layout_width="wrap_content"
    android:layout_height="wrap_content"
    android:fontFamily="@font/{name}"
    android:importantForAccessibility="yes"
    android:includeFontPadding="false"
    android:letterSpacing="{track}"
    android:maxLines="1"{sh} />
''')
            faces.append((w, name))
            print(name, (RES / "font" / f"{name}.ttf").stat().st_size)
        rows.append((fid, label, track, faces))

    src = "MaterialSymbolsRounded[FILL,GRAD,opsz,wght]"
    cps = dict(l.split() for l in fetch(MS, src + ".codepoints").read_text().splitlines())
    names = sorted(set(ICONS))
    missing = [n for n in names if n not in cps]
    if missing: print("missing icons:", missing)
    names = [n for n in names if n in cps]
    for tag, fill in (("line", 0), ("fill", 1)):
        f = TTFont(fetch(MS, src + ".ttf"))
        f = do_subset(f, [int(cps[n], 16) for n in names], drop_layout=True)
        f = instantiateVariableFont(f, dict(FILL=fill, GRAD=0, opsz=24, wght=500))
        f.save(RES / "font" / f"f_icons_{tag}.ttf")
        print("icons", tag, (RES / "font" / f"f_icons_{tag}.ttf").stat().st_size)

    k = ["// Generated by tools/build_fonts.py. Do not edit.", "package com.aalish.tessera.core.draw", "", "import com.aalish.tessera.R", "",
         "/** One static weight of a bundled font, with the matching RemoteViews layouts. */",
         "class FontFace(val weight: Int, val font: Int, val clock: Int, val clockShadow: Int, val chrono: Int, val chronoShadow: Int)", "",
         "/** A bundled font family. [tracking] is the letter spacing in em used at display sizes. */",
         "class FontFamilyDef(val id: String, val label: String, val tracking: Float, val faces: List<FontFace>)", "",
         "val FONT_TABLE: List<FontFamilyDef> = listOf("]
    for fid, label, track, faces in rows:
        k.append(f'    FontFamilyDef("{fid}", "{label}", {track}f, listOf(')
        for w, n in faces:
            s = n[2:]
            k.append(f"        FontFace({w}, R.font.{n}, R.layout.tc_{s}, R.layout.tc_{s}_s, R.layout.ch_{s}, R.layout.ch_{s}_s),")
        k.append("    )),")
    k.append(")")
    (KT / "FontTable.kt").write_text("\n".join(k) + "\n")
    k = ["// Generated by tools/build_fonts.py. Do not edit.", "package com.aalish.tessera.core.draw", "",
         "/** Material Symbols Rounded names bundled in f_icons_line / f_icons_fill, mapped to codepoints. */",
         "val ICON_CODEPOINTS: Map<String, Int> = hashMapOf("]
    k += [f'    "{n}" to 0x{cps[n]},' for n in names] + [")"]
    (KT / "IconTable.kt").write_text("\n".join(k) + "\n")

main()
