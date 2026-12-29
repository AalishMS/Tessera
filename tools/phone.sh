#!/bin/bash
# Build the debug app and put it on the connected phone.
cd "$(dirname "$0")/.." && flock /tmp/tessera-gradle.lock ./gradlew -q :app:assembleDebug 2>&1 | grep -E "^e:|rror:|FAILED" ; adb ${PHONE:+-s $PHONE} install -r app/build/outputs/apk/debug/app-debug.apk | tail -1
