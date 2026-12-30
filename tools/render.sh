#!/usr/bin/env bash
# Renders widget faces to PNG contact sheets without a device.
# Usage: tools/render.sh [only=a,b] [mode=styles|grains|looks|sizes] [sizes=2x2,4x2] [opts='k=v;k=v'] [out=dir]
#                         [looks='Clean;Dots;Pixel'] [time=23:58]      several looks in one run; another time of day
# Usage: tools/render.sh check [only=a,b]     draws every style at extreme sizes, with no data, in three looks
set -euo pipefail
cd "$(dirname "$0")/.."
test=render
args=()
for a in "$@"; do
  if [ "$a" = check ]; then test=allFacesDrawEverywhere; else args+=("-Prender.$a"); fi
done
# One Gradle build at a time on this machine, across every worktree.
exec flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest --tests "*RenderHarness.$test" "${args[@]}"
