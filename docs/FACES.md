# Writing widget faces

Tessera is a native Android home-screen widget app. Every widget is one Kotlin draw function on a `Scene`.
The same function draws the in-app preview and the home-screen bitmap, so what you render on the JVM is what people get.

Read these first, in order:

1. `core/draw/Scene.kt`: the drawing DSL. Units are dp, origin top left, `w` x `h` is the real size.
2. `core/color/Palette.kt`, class `WColors`: the colour roles.
3. `core/model/WidgetSpec.kt`, `core/model/Actions.kt`, `core/data/Snapshot.kt`: spec, options, tap actions, data.
4. `widgets/home/Tasks.kt`: a finished example.

## See your work

```
tools/render.sh only=battery                       # every style at 6 sizes, alternating dark and light
tools/render.sh only=battery mode=looks            # first style on all 8 backdrops, dark and light
tools/render.sh only=battery mode=sizes opts='style=ring'   # 1x1 to 5x4 sweep of one style
tools/render.sh only=battery opts='font=dot;backdrop=Clear' # any config override; other keys become options
tools/render.sh check only=battery                 # extreme sizes, null data, live/preview parity. Must pass.
```

PNGs land in `renders/`. Open them with the Read tool and judge them like a designer. A sheet you have not looked at does not count.

## Rules

- Colours come from `c.*` only, so wallpaper and custom colours, light, dark and all backdrops work. The exceptions are things with a colour of their own (event colours, album art, sun and moon), and those must still read on every backdrop.
- `Backdrop.Clear` means bare wallpaper behind the content. `c.*` already switches to white or dark ink. Do not fake a panel.
- Every size from 52x52 up to 440x520 must look intentional. Recompose at breakpoints: drop secondary content, switch from column to row, let the hero grow. Do not just scale. Nothing people read goes below 11 units.
- Text that shows the current time or date uses `clock(...)` sized with `fitClock(...)`. The engine redraws the widget when that text changes, so it needs no `refresh` of its own, and it can be clipped, rotated or painted over. `analog`, `chrono`, `motion` and `list` are native overlays: they always sit on top and ignore rotation and clipping. Anything else drawn from `d.now` needs a `refresh` that matches how fast it goes stale. `chrono` while running uses the system font.
- Draw the same live items in light and dark. `check` enforces it.
- Big numbers and words use `Voice.Display` so the user's font applies; small labels use `Voice.Label`. Test with `font=dot`, `font=wide`, `font=serif` and `font=condensed`: widths differ a lot, so always `fit`.
- Centre numbers by digit height (`textMid`), never by eye. Keep corners concentric (`innerRadius`).
- Null data: call `needs(icon, "Allow …", Action.Page("permissions/<Need>"))` and return.
- Every widget sets `description` and has useful tap zones. The whole widget should do something; controls get their own zones.
- Copy is sentence case, plain and short. No ALL-CAPS labels, no "WORD · WORD" strings, no exclamation marks.
- Icons: `icon("name")` from `IconTable.kt`. If one is missing, add it to `tools/build_fonts.py` and run `uv run tools/build_fonts.py ~/.cache/tessera-fonts`.
- `core/` is shared. Small additive helpers are fine; do not change existing behaviour or signatures.

## On the phone

The launcher uses 4 or 5 columns depending on the phone, so a 2x2 can be about 125x200 units and a 4x2 about 271x200. Check narrow cells too.
