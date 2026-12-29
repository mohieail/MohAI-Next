#!/usr/bin/env bash
# Run emulator tests and validate the evidence collected by android-emulator-runner.
set +e
./gradlew connectedDebugAndroidTest --no-daemon --info
test_status=$?

mkdir -p app/build/reports/androidTests/connected/debug
adb logcat -d -v threadtime > app/build/reports/androidTests/connected/debug/emulator-logcat.txt

if [ "$test_status" -ne 0 ]; then
  exit "$test_status"
fi

evidence_root="app/build/outputs/connected_android_test_additional_output"
evidence_count=$(find "$evidence_root" -type f -name '*.png' 2>/dev/null | wc -l | tr -d ' ')
echo "Collected animation evidence PNG files: $evidence_count"
find "$evidence_root" -type f -name '*.png' -print 2>/dev/null

if [ "$evidence_count" -ne 14 ]; then
  echo "::error::Expected 14 animation evidence PNG files, found $evidence_count."
  exit 1
fi

exit 0
