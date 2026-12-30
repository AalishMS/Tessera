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
tools/render.sh only=battery opts='look=Dots'      # wearing a look: Dots, "Dots, light", Pixel, "Pixel, dark", Glass...
tools/render.sh only=battery mode=looks            # first style on all 6 backdrops, dark and light
tools/render.sh only=battery mode=sizes opts='style=ring'   # 1x1 to 5x4 sweep of one style
tools/render.sh only=battery opts='font=dot;backdrop=Clear' # any config override; other keys become options
tools/render.sh only=clock_digital clock=24 alarm=none      # 24-hour time, no alarm; alarm=30 is one 30 hours from now
tools/render.sh check only=battery                 # extreme sizes, null data, live/preview parity. Must pass.
```

PNGs land in `renders/`. Open them with the Read tool and judge them like a designer. A sheet you have not looked at does not count.

## Grain: smooth, dots, pixels

`cfg.grain` says what marks are made of. In Dots the widget is a dot-matrix display; in Pixels it is pixel art. Both are
drawing styles, not fonts: a smooth ring, a gradient or a Material icon next to dotted digits breaks the illusion at once.
`Scene.dotted`, `Scene.blocky` and `Scene.grainy` tell you which one is on. One draw function serves all three.

What you get for free: `text`, `clock`, `icon`, `arc`, `ring`, `line`, `circle`, `tile`, `panel` and thin rounded `rect` bars
already follow the grain. Grid fonts snap to whole device pixels, so always size with `fit` or `fitClock` and ask `digitH` for heights.

Say what you mean and let the look draw it (`core/draw/Grain.kt`):

| Call | Smooth | Dots and Pixels |
|---|---|---|
| `meter(r, frac, tip = c.pop)` | bar | string of marks; the last lit one takes `tip` |
| `dial(x, y, r, width, frac, tip = c.pop)` | ring | ring of marks, same |
| `columns(r, values) { color }` | bar chart | stacks of marks over faint unlit ones |
| `lattice(r, pitch) { col, row, cols, rows -> color }` | small dots | a grid you colour cell by cell; 0 leaves a hole |
| `outline(r, radius)`, `panelOutline()` | squircle | stepped corner in Pixels. Use these, never `Shapes.squircle` |

- No gradients, glows, shadows or translucent layers in dots and pixels. A mark is lit, dim or off.
- Unlit marks are part of the design. A ring, bar or chart shows its empty cells in `c.track`.
- Marks near each other share one pitch and line up. Match rings and bars to `textCell(size)` when they sit beside big digits.
- Big shapes that carry text (a play button, today's tile) may stay solid.

### One thing pops

`c.pop` is the single loud colour, the way a red dot or a red "1" works on Nothing and OnePlus phones. In the Dots look all
else is black, white and grey; the Pixel look pops the opposite of the wallpaper's hue, such as yellow on navy. Give it to exactly one thing per widget, the thing that is true right now: today, the current
hour, the last lit mark, the second hand, the unread count. Never a whole ring, a whole word in a sentence, or decoration.
`text`, `textMid` and `clock` take `pop = { str, i -> ... }` to colour single characters. In the other looks `c.pop` equals
`c.accent` unless the user picked one, so use it freely.

## Rules

- Colours come from `c.*` only, so wallpaper and custom colours, light, dark and all backdrops work. Dots and Pixels included. The exceptions are things with a colour of their own (event colours, album art, sun and moon), and those must still read on every backdrop.
- `Backdrop.Clear` means bare wallpaper behind the content. `c.*` already switches to white or dark ink. Do not fake a panel.
- Every size from 52x52 up to 440x520 must look intentional. Recompose at breakpoints: drop secondary content, switch from column to row, let the hero grow. Do not just scale. Nothing people read goes below 11 units, except the user's own words in a single cell, which shrink rather than get cut.
- Text that shows the current time or date uses `clock(...)` sized with `fitClock(...)`. The engine redraws the widget when that text changes, so it needs no `refresh` of its own, and it can be clipped, rotated or painted over. `analog`, `chrono`, `motion` and `list` are native overlays: they always sit on top and ignore rotation and clipping. Anything else drawn from `d.now` needs a `refresh` that matches how fast it goes stale. `chrono` while running uses the system font.
- Draw the same live items in light and dark. `check` enforces it.
- Big numbers and words use `Voice.Display` so the user's font applies; small labels use `Voice.Label`. Test with `font=dot`, `font=wide`, `font=serif` and `font=condensed`: widths differ a lot, so always `fit`.
- Centre numbers by digit height (`textMid`), never by eye. Keep corners concentric (`innerRadius`).
- Clocks show the next alarm with `alarmText` and `alarmLine` (`widgets/time/AlarmLine.kt`), or `alarmCells` on a `Board`. It is `c.dim`, never pops, comes after the date and is the first thing to go when space is short. Keep the calendar's tap zone off it.
- A tap on weather is `Action.Weather`. In a widget that only shows weather on the side, add that zone only when `cfg.tap` is blank, so the user's own choice covers it.
- Null data: call `needs(icon, "Allow …", Action.Page("permissions/<Need>"))` and return.
- Every widget sets `description` and has useful tap zones. The whole widget should do something; controls get their own zones.
- Copy is sentence case, plain and short. No ALL-CAPS labels, no "WORD · WORD" strings, no exclamation marks.
- Icons: `icon("name")` from `IconTable.kt`. If one is missing, add it to `tools/build_fonts.py` and run `uv run tools/build_fonts.py ~/.cache/tessera-fonts`.
- Every design has to earn its place: a different idea, not the same card with parts moved. Two good styles beat five.
- `core/` is shared. Small additive helpers are fine; do not change existing behaviour or signatures.

## On the phone

The launcher uses 4 or 5 columns depending on the phone, so a 2x2 can be about 125x200 units and a 4x2 about 271x200. Check narrow cells too.
