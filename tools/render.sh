#!/usr/bin/env bash
# Renders widget faces to PNG contact sheets without a device.
# Usage: tools/render.sh [only=a,b] [mode=styles|grains|looks|sizes] [sizes=2x2,4x2] [opts='k=v;k=v'] [out=dir]
#                         [looks='Clean;Dots;Pixel'] [time=23:58]      several looks in one run; another time of day
#                         [clock=24] [alarm=none|30]                   24-hour clock; no alarm, or one 30 hours from now
# Usage: tools/render.sh check [only=a,b]     draws every style at extreme sizes, with no data, in three looks
# Usage: tools/render.sh hero                 draws docs/hero.webp, the README picture
# Usage: tools/render.sh site [only=a,b]  draws the website: pictures and colours in site/faces/ and site/faces.js
set -euo pipefail
cd "$(dirname "$0")/.."
test=RenderHarness.render
args=()
for a in "$@"; do
  case "$a" in
    check) test=RenderHarness.allFacesDrawEverywhere ;;
    hero) test=HomeScreens.hero; args+=("-Prender.mode=hero") ;;
    site) test=SiteFaces.site; args+=("-Prender.mode=site") ;;
    *) args+=("-Prender.$a") ;;
  esac
done
# One Gradle build at a time on this machine, across every worktree.
flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest --tests "*$test" "${args[@]}"
if [[ $test == SiteFaces.site ]]; then uv run -q tools/site_pictures.py; fi
