#!/usr/bin/env bash
set -uo pipefail
mkdir -p artwork-evidence
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.tavro.ui.components.NativeArtworkPreviewInstrumentedTest --no-daemon
rc=$?
adb exec-out run-as com.tavro.app cat files/native-home.png > artwork-evidence/native-home.png || true
adb exec-out run-as com.tavro.app cat files/native-details.png > artwork-evidence/native-details.png || true
adb logcat -d -s TavroHeroTrailer > artwork-evidence/trailer.log || true
exit "$rc"
