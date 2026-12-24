#!/usr/bin/env bash
# Records the SHA-256 of every build dependency in gradle/verification-metadata.xml, which Gradle checks on each build.
# Run it after changing a version in gradle/libs.versions.toml, and commit the result with that change: the diff shows
# exactly which files are new (docs/Release.md, "Dependency checksums").
set -euo pipefail

cd "$(dirname "$0")/.."

./gradlew --write-verification-metadata sha256 --no-configuration-cache --no-build-cache \
  spotlessCheck detekt lintLocalDebug testLocalDebugUnitTest assembleLocalDebug assembleProdRelease \
  :app:verifyReleaseKeepRules :app:assembleLocalDebugAndroidTest :build-logic:convention:test

# Gradle fetches the emulator test's own tools only when that test runs.
if adb devices 2>/dev/null | grep -q 'device$'; then
  ./gradlew --write-verification-metadata sha256 --no-configuration-cache :app:connectedLocalDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.package=io.github.rupakc.travelplanner.smoke
else
  echo "No emulator or phone connected: after an update of the Android Gradle plugin, connect one and run this again."
fi

# Gradle records only this computer's aapt2; add the ones that other systems download.
scripts/add-aapt2-checksums.py gradle/verification-metadata.xml
