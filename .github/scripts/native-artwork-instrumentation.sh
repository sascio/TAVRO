#!/usr/bin/env bash
# Field-playback fix (sascio): one retry for emulator/instrumentation
# flakes. Evidence from a652b47: real-native-playback failed while the
# Android playback code was byte-identical to 488fd25, where the same
# job passed (20:03:14Z) -- a652b47 touched only iOS/JVM Room builders
# plus a commonMain comment. The test itself is timing-sensitive on a
# swiftshader emulator (20s first-frame waitUntil, 800ms sleep, then a
# screenshot pixel assert), and this script had no retry, so a single
# slow emulator boot/render turned the whole job red. A deterministic
# code failure still fails both attempts; only a one-off flake passes.
set -uo pipefail
mkdir -p artwork-evidence

run_tests() {
  ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.tavro.ui.components.NativeArtworkPreviewInstrumentedTest --no-daemon
}

run_tests
rc=$?
if [ "$rc" -ne 0 ]; then
  echo "native-artwork instrumentation failed (rc=$rc); preserving first-attempt evidence and retrying once"
  adb logcat -d -s TavroHeroTrailer > artwork-evidence/trailer-attempt1.log || true
  adb exec-out run-as com.tavro.app cat files/native-home.png > artwork-evidence/native-home-attempt1.png || true
  adb exec-out run-as com.tavro.app cat files/native-details.png > artwork-evidence/native-details-attempt1.png || true
  run_tests
  rc=$?
fi
adb exec-out run-as com.tavro.app cat files/native-home.png > artwork-evidence/native-home.png || true
adb exec-out run-as com.tavro.app cat files/native-details.png > artwork-evidence/native-details.png || true
adb logcat -d -s TavroHeroTrailer > artwork-evidence/trailer.log || true
exit "$rc"
