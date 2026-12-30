# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Tessera is a native Android home screen widget app (`com.aalish.tessera`, single module `:app`, minSdk 31). Kotlin throughout; Compose is used only for the app's own screens. Widgets are drawn on a canvas and sent to the launcher as RemoteViews.

## Commands

Every Gradle build on this machine takes the same lock, across all worktrees. The `tools/` scripts take it themselves; do not wrap them in it again.

```bash
flock /tmp/tessera-gradle.lock ./gradlew -q :app:assembleDebug
flock /tmp/tessera-gradle.lock ./gradlew -q :app:assembleRelease     # R8, signed with the release key
PHONE=<serial> tools/phone.sh                                        # build debug and install over adb

# All tests and lint together: one invocation runs them side by side
flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest :app:lintDebug

# One test, for one widget
flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest --tests "*RenderHarness.allFacesDrawEverywhere" -Prender.only=moon
```

Lint never fails the build (`abortOnError = false`), so read `app/build/reports/lint-results-debug.txt`. It currently lists 3 errors: two `MissingPermission` in `Weather.kt` and one `WrongConstant` in `Scene.kt`.

The tests are Robolectric with native graphics, and they double as tools. There are no instrumented tests.

```bash
tools/render.sh only=battery                    # every style at 6 sizes → renders/battery.png
tools/render.sh only=battery mode=looks         # every backdrop, light and dark
tools/render.sh only=battery mode=sizes opts='style=ring;font=dot;backdrop=Clear'
tools/render.sh only=battery looks='Clean;Dots;Pixel'   # one sheet per look → renders/battery-dots.png
tools/render.sh only=sun time=23:58             # another time of day
tools/render.sh only=clock_digital clock=24 alarm=none   # 24-hour time; alarm=30 sets the next alarm 30 hours from now
tools/render.sh check [only=a,b]                # every style, in three looks, at extreme sizes and with no data; no output = pass
tools/render.sh hero                            # docs/hero.webp, the README picture
tools/render.sh site                            # the website's pictures and colours; only=music,pixel-fuji redraws those sheets or looks
tools/generate.sh                               # after adding, renaming or restyling a widget
uv run tools/build_fonts.py ~/.cache/tessera-fonts   # after changing fonts or icons
uv run tools/fetch_photos.py ~/.cache/tessera-photos # after changing the built-in photos
uv run tools/site_fonts.py ~/.cache/tessera-fonts    # then, if the dot or pixel lettering changed, the website's copy
```

`-Prender.only=<ids>` with `--tests "*PhoneSheet*"` renders the tighter cell sizes of a 5-column phone to `renders/<id>-phone.png`. `renders/` and `dist/` are git-ignored.

On a device, debug builds log each redraw under the logcat tag `Tessera`, and `adb shell am start -n com.aalish.tessera/.dev.FakePlayer` starts a silent media session for testing the music widget.

## Architecture

### One draw function per widget

A widget is a `WidgetSpec` (`core/model/WidgetSpec.kt`): its styles, options, the data it `needs`, how often it refreshes, and `draw: Scene.() -> Unit`. `widgets/Registry.kt` lists them all in gallery order. `Scene` (`core/draw/`) is the drawing DSL.

`FaceRenderer` runs that same function for the launcher, for the gallery and editor previews (`ui/Face.kt`) and for the JVM renders, so a rendered PNG shows what the home screen shows.

Read `docs/FACES.md` before writing or changing a face. It has the rules on sizes, colours, copy, icons and checking the result.

### Smooth, dots and pixels

`WidgetConfig.grain` picks how a face is drawn, and the same `draw` serves all three. `Scene.dotted`, `blocky` and `grainy` tell a face which one it is in. Text, icons, rings, bars and panels already follow the grain: icons become the hand-made sprites in `core/draw/Sprites.kt`, and `core/draw/Grain.kt` and `Halftone.kt` hold the rest. `c.pop` is the one colour that stands out, so use it for a single thing per face.

### Live elements

A bitmap cannot tick or scroll. When `FaceRenderer` is given a `LiveSink`, calls such as `analog`, `chrono`, `motion`, `list`, `tap` and system-font `clock` are recorded instead of drawn. `RemoteRenderer` then builds `widget_root.xml` from the face bitmap (light and dark versions are both sent) with native views on top for the recorded items. A face must record the same live items in light and dark, which `check` enforces.

### Updates

`Updater.update` is the only path to the home screen: `Sources.snapshot` loads only what the placed widgets need, `RemoteRenderer.build` draws, `updateAppWidget` sends. It is called by the widget providers, `TickReceiver`, `SystemReceiver`, tap actions, workers (`core/work/Jobs.kt`), `MediaListener` and `MainActivity.onStart`.

`Updater.schedule` sets one non-waking alarm at the fastest pace any placed widget asks for. Android does not wake an app when the wallpaper changes, so `Updater.tick` compares a wallpaper fingerprint and redraws everything if it differs.

Taps are `Action` values. `Taps.kt` maps them to PendingIntents: screens open directly, everything else goes through `ActionReceiver` and redraws. A new background action must also be added to `Taps.isBackground`.

`Action.Weather` opens the phone's weather app, and `WeatherApp` finds it when the widget is tapped, not when it is drawn. Add a package to its list only if you have seen it on a phone or in its store listing. `Action.Page("weather")` is Tessera's own page and is for choosing a place.

`Need.Alarm` is the phone's next alarm clock. Android announces changes with `NEXT_ALARM_CLOCK_CHANGED`, so `SystemReceiver` redraws those widgets and nothing polls.

### State and colour

`Store` keeps everything in one SharedPreferences file: `cfg:<id>` for a widget's config, `st:<id>` for its state, plus the house look, tasks, weather and place. `Store.setConfig` fixes unset date defaults when a widget is saved, so a countdown does not drift.

`Ambience` reads the wallpaper into an `Ambient`, and `WColors.resolve` turns that into colour roles using the app's own OKLCH palette (`core/color`), not Material You. Faces use those roles (`c.*`) and never fixed colours.

`Snapshot.sample` marks shop-window data, for the gallery and picker images. `Snapshot.posed` marks sample data on a made-up date.

### Generated files

Do not edit these by hand:

- By `tools/generate.sh`: `core/provider/Providers.kt`, `res/values/faces.xml`, `res/xml/face_*.xml`, `res/drawable-nodpi/pick_*.webp`, and the manifest block between the `generated:providers` markers.
- By `tools/build_fonts.py`: `FontTable.kt`, `IconTable.kt` and the font files.
- By `tools/render.sh site`: `site/faces/` and `site/faces.js`. By `tools/site_fonts.py`: `site/fonts/`.
- By `tools/fetch_photos.py`: `core/data/PhotoTable.kt`, `assets/photos/` and `docs/PHOTOS.md`.

### Website

`site/` is plain HTML, CSS and JS, and a push to `main` that touches it deploys it to https://aalishms.github.io/Tessera/. `SiteFaces.kt` draws every widget in ten looks (Smooth and Pixel on four wallpapers, Dots light and dark) and writes the palette the app picks for each wallpaper to `faces.js`, so the page uses the app's real colours. Run `tools/render.sh site` after a design changes. The page draws only the running clock itself, copying the Classic digital clock.

The numbers on the page (widgets, designs, typefaces, shapes, backgrounds) are typed into `index.html`. A new widget appears at the end of its group until it is placed in `SHELVES` in `app.js`. `card.png` is a screenshot of the top of the page at 1200x630.

### Launcher workarounds that look removable but are not

- The invisible 1px padded `FrameLayout` in `widget_root.xml` and `widget_probe.xml` stops OxygenOS and ColorOS from squashing widgets.
- `SizeProbe` measures the real widget height, because some launchers report it wrongly.
- `SizeProbe.edgeToEdge` adds a margin to 1×1 widgets on OxygenOS and ColorOS, which give them none.
- `SizeProbe.stepsInset` moves Pixel panels in by 2.5 dp there, because that launcher cuts every widget to a 15 dp curve and would round off the steps.
- The `ListView` sits in `widget_root.xml` itself because lists only receive their rows in the root layout.
- `forceDarkAllowed="false"` on both roots stops OxygenOS from inverting faces in dark mode, which turned white digits on a dark wallpaper black.
- `face_exact` shows the face unscaled where the size was measured. `face` stretches it to fit, and even 2 px of stretch makes dots and pixels uneven.
- `list_box` comes before `live` in `widget_root.xml`, with elevation to draw it on top. OxygenOS looks for a list only inside the first full-size layout under the finger, and opens the app drawer if it finds none.
- `Updater.onMinute` is called by both the alarm and `TIME_TICK`. OxygenOS delays exact alarms by up to 45 seconds to group them with other apps' alarms, and `TIME_TICK` is on time but only reaches a running app.

## Privacy and release

Open-Meteo (weather and place search) is the only network service, and coordinates are rounded to about 1 km before they are sent. There are no analytics. Keep it that way unless asked.

Release builds are signed with the key in `~/.config/tessera/`, outside the repository, and fall back to the debug key where that is missing. Android only installs an update signed with the same key, so never replace it. A phone with a debug build has to uninstall it before the release will install, and the other way round.

To release, raise `versionCode` and `versionName`, build, and publish the APK under the name `Tessera.apk`, because the website links to `releases/latest/download/Tessera.apk`:

```bash
cp app/build/outputs/apk/release/app-release.apk dist/Tessera.apk
gh release create v1.1 dist/Tessera.apk --title "Tessera 1.1" --notes "..."
```
