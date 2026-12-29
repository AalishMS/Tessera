#!/usr/bin/env bash
# Regenerates provider classes, widget metadata, manifest entries and picker images from the registry.
# Run it after adding, renaming or restyling a widget.
set -euo pipefail
cd "$(dirname "$0")/.."
exec flock /tmp/tessera-gradle.lock ./gradlew -q :app:testDebugUnitTest --tests "*GenerateProviders*" -Prender.mode=generate
