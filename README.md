# Tessera

Home screen widgets for Android 12 and newer. 39 widgets, 142 designs, all drawn by the app itself, all resizable to any size, all coloured from your wallpaper.

![Tessera on a OnePlus Nord and on stock Android](docs/hero.png)

## What it does

- **Colour:** follows the wallpaper by default, or a colour you pick, with several palette styles. Light and dark switch with the phone.
- **Backgrounds:** solid, tonal, vivid, gradient, glass, outline, transparent or black, with adjustable opacity, corners and nine shapes.
- **Size:** every widget lays itself out again at every size, from 1×1 to full width.
- **Looks:** choose one in the gallery and every widget wears it. Save your own and apply it everywhere.
- **Live parts:** second hands, timers, scrolling lists, music controls, ticking off tasks, habits, water and counters all work on the home screen.
- **Private:** no account, no ads, no analytics. The only network calls are to Open-Meteo for weather, with coordinates rounded to about a kilometre.

## Widgets

| | |
|---|---|
| Clocks | Digital, analog, word, flip, world |
| Dates | Date, month, agenda, time gone, year in dots, countdown |
| Weather | Weather, forecast, sun, moon, air |
| Body | Water, steps, screen time |
| Phone | Battery, phone, app dock, search, quick toggles |
| Media | Now playing, photo |
| Personal | Tasks, note, habit, focus timer, counter, life in weeks, lettering, daily line, dice, palette |
| Mixes | Bento, at a glance, rings |

## Build

```
./gradlew :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
tools/phone.sh                     # build the debug app and install it (PHONE=<serial> to choose)
tools/render.sh only=moon          # draw a widget's designs to renders/ without a device
tools/render.sh check              # draw everything at extreme sizes and with no data
tools/generate.sh                  # rerun after adding or renaming a widget
```

The release build is signed with the local debug key. Use your own key before publishing it anywhere.

## How it works

Each widget is one draw function on a `Scene`, measured in dp. The gallery, the editor, the launcher and the test renders all call that same function, so the preview is what you get. On the launcher, the face is one bitmap, with Android's own views on top for anything that moves or can be tapped.

`docs/FACES.md` explains how to write a new one. A silent stand-in for a music app ships in debug builds: `adb shell am start -n com.aalish.tessera/.dev.FakePlayer`.
