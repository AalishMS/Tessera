# Tessera

Home screen widgets for Android 12 and newer. 36 widgets, 74 designs, each in three ways of drawing: smooth, dots and pixels. All drawn by the app itself, all resizable to any size, all coloured from your wallpaper.

**[Download the APK](https://github.com/AalishMS/Tessera/releases/latest/download/Tessera.apk)** (Android 12 or newer), or **[see them all on the website](https://aalishms.github.io/Tessera/)**, where you can switch the look, change the wallpaper and drag a widget to any size.

![Four home screens: Dots, Pixel, Dots in light, and Clean](docs/hero.webp)

*Drawn by the app's own renderer over its built-in photos (`tools/render.sh hero`), not screenshots.*

## What it does

- **Dots:** every widget as a dot-matrix display, with its own lettering, icons and weather pictures. One colour pops: red, your wallpaper's, its opposite, or one you pick.
- **Pixel:** the same widgets as pixel art.
- **Colour:** follows the wallpaper by default, or a colour you pick, with several palette styles. Light and dark switch with the phone.
- **Backgrounds:** solid, tonal, glass, outline, transparent or black, with adjustable opacity, corners and nine shapes.
- **Size:** every widget lays itself out again at every size, from 1×1 to full width.
- **Looks:** choose one in the gallery and every widget wears it. Save your own and apply it everywhere.
- **Photos:** a photo widget with 18 pictures built in, or your own, also in dots, pixels or black and white.
- **Live parts:** second hands (not in Pixel, where hands move once a minute), timers, scrolling lists, music controls, ticking off tasks, habits, water and counters all work on the home screen.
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
| Personal | Tasks, note, habit, focus timer, counter, life in weeks, lettering, dice |
| Mixes | Bento, at a glance |

## Build

```
./gradlew :app:assembleRelease     # app/build/outputs/apk/release/app-release.apk
tools/phone.sh                     # build the debug app and install it (PHONE=<serial> to choose)
tools/render.sh only=moon          # draw a widget's designs to renders/ without a device
tools/render.sh check              # draw everything at extreme sizes and with no data, in three looks
tools/generate.sh                  # rerun after adding or renaming a widget
tools/render.sh site               # redraw the pictures on the website
```

The release build is signed with the key described in `~/.config/tessera/signing.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), or with your debug key if you have no such file.

## How it works

Each widget is one draw function on a `Scene`, measured in dp. The gallery, the editor, the launcher and the test renders all call that same function, so the preview is what you get. On the launcher, the face is one bitmap, with Android's own views on top for anything that moves or can be tapped.

`docs/FACES.md` explains how to write a new one. `docs/PHOTOS.md` credits the built-in pictures. A silent stand-in for a music app ships in debug builds: `adb shell am start -n com.aalish.tessera/.dev.FakePlayer`.

## Website

`site/` is a static page with no build step, published to GitHub Pages by `.github/workflows/pages.yml` on every push to `main` that changes it. To see it locally: `python3 -m http.server -b 127.0.0.1 -d site`.

## Credits

The dot and pixel lettering is built from [Departure Mono](https://github.com/rektdeckard/departure-mono) and [Jersey 10](https://github.com/google/fonts/tree/main/ofl/jersey10), both under the SIL Open Font License. The built-in pictures are credited in `docs/PHOTOS.md`.
