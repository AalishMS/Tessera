# Redesign brief (temporary, delete before merging to main)

The owner looked at the app and said it reads as "a lot of AI slop put together": 142 designs that are mostly the same
rounded card with a lavender accent. What they love: the dot look and the pixel text. What they asked for: cut the ugly and
redundant designs, make dots and pixels much better, let one theme colour pop "like OnePlus and Nothing OS do".

The engine is done. Read `docs/FACES.md` (all of it, the grain section above all), `core/draw/Grain.kt` and the grain part of
`core/draw/Scene.kt`. Your job is one family of faces: cut, then make what is left excellent.

## What to do

1. Cut the styles listed for your family. Delete their code and any helpers and options that only they used. A widget saved with
   a removed style falls back to the first style by itself, so there is nothing to migrate. Put the strongest style first.
2. Convert what stays to `meter`, `dial`, `columns`, `lattice`, `gridded`, `outline`, `panelOutline` where that is what the code
   means, and give `c.pop` to the one thing that deserves it.
3. Make each remaining style great in Dots and in Pixel. Do not settle for the smooth layout with other marks: where a dot
   matrix or pixel art suggests a better composition, branch on `dotted`/`blocky`/`grainy` and draw that. Think of Nothing OS
   widgets, train-station flip-dot boards, LED tickers, Teenage Engineering displays, Game Boy and Playdate interfaces.
   Big confident type, a lot of empty panel, unlit cells as texture, one red dot.
4. Fix what is visibly weak in the smooth look too: text over the edge of a bar, a tiny thing alone in a big card, filler
   captions, everything centred for no reason, gradients and glows.

## How it is judged

A designer who dislikes generic work looks at every style in Dots, "Dots, light", Pixel, "Pixel, dark" and the default look, at
1x1, 2x1, 4x1, 2x2, 4x2 and the default size, plus the narrow phone cells (`--tests "*PhoneSheet*"`). Typical failures:

- text touching or crossing something, cut off, or ellipsised when there was room
- marks that do not line up, half marks, two different pitches side by side
- the pop colour on two things, on nothing, or on a whole block
- a smooth element left over in a grid look
- empty-looking 4x2 with content huddled in a corner; or crowded 1x1
- labels that say nothing ("Focus" under a focus timer)

Render, read the PNG, criticise, fix, repeat. Do at least three honest rounds per widget. Crop and enlarge (ImageMagick `convert`)
to check alignment at pixel level. `tools/render.sh only=a,b opts='look=Dots'` takes about 10 s. Renders share one lock with other
agents, so ask for several widgets in one call and use `out=` to keep looks apart.

## Rules of the road

- You are in your own git worktree. If `local.properties` is missing, copy it from /home/aalish/projects/widget/.
- Do the work yourself, no subagents. Only touch your family's files. Small additive helpers in your family's util file are fine.
  If the engine in `core/` is wrong or lacks something, fix it if it is tiny and safe, and say so clearly in your report.
- `icon()` draws a hand-made 11x11 sprite in dots and pixels, `sky()` a weather sprite (23x21 from 44 dp, 13x11 below), and
  `sprite(MOONS[i], ...)` a moon. An icon stays in one colour unless you pass `pop`; a sky pops its sun by default, so pass
  `pop = c.text` where several skies stand in a row. You may redraw a sprite in `core/draw/Sprites.kt` if it looks poor.
- Do not run `tools/generate.sh`; the main thread does that at the end. No phone is attached.
- Before you finish: `tools/render.sh check only=<your widgets>` prints nothing, and
  `flock /tmp/tessera-gradle.lock ./gradlew -q :app:assembleDebug` succeeds.
- Commit on your worktree branch. Report: branch, final SHA, styles kept, cut and added, options added or removed, any core edits,
  absolute paths of your final sheets, and what you are still unhappy with. Be honest; the main thread will look at the sheets.
