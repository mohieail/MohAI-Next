#!/usr/bin/env bash
# Run emulator tests and validate the evidence collected by android-emulator-runner.
set +e
./gradlew connectedDebugAndroidTest --no-daemon --info
test_status=$?

mkdir -p app/build/reports/androidTests/connected/debug
adb logcat -d -v threadtime > app/build/reports/androidTests/connected/debug/emulator-logcat.txt

if [ "$test_status" -ne 0 ]; then
  echo "::group::Android instrumentation failure details"
  python3 - <<'PY'
import glob
import xml.etree.ElementTree as ET

reports = glob.glob("app/build/outputs/androidTest-results/connected/**/*.xml", recursive=True)
found = False
for report in reports:
    try:
        root = ET.parse(report).getroot()
    except (ET.ParseError, OSError):
        continue
    for case in root.iter("testcase"):
        failures = list(case.findall("failure")) + list(case.findall("error"))
        for failure in failures:
            found = True
            print(f"FAILED TEST: {case.get('classname', '<unknown>')}.{case.get('name', '<unknown>')}")
            print(f"DETAIL: {failure.get('message', '')}")
            if failure.text:
                print(failure.text[-12000:])
if not found:
    print("No failure nodes found in connected Android test XML reports.")
PY
  echo "::endgroup::"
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
