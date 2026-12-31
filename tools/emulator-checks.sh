#!/usr/bin/env bash
# Runs on the CI emulator: installs the debug app, takes screenshots of each screen,
# then runs the in-app self-test (translation + natural voices) and saves the log.
set -x
OUT=${1:-shots}
mkdir -p "$OUT"
PKG=dev.bkar81.twowaytalk
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant $PKG android.permission.RECORD_AUDIO || true
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
shot() { # name, extras...
  local name=$1; shift
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/.MainActivity "$@"
  sleep 7
  adb exec-out screencap -p > "$OUT/$name.png"
}
shot 01-home --ez demo true --ez split true --ez large false
shot 02-conversation-split --es open CONVERSATION --ez demo true --ez split true
shot 03-conversation-single --es open CONVERSATION --ez demo true --ez split false
shot 04-conversation-large --es open CONVERSATION --ez demo true --ez split true --ez large true
shot 05-packs --es open PACKS --ez demo true --ez large false
shot 06-settings --es open SETTINGS --ez demo true
shot 07-history --es open HISTORY --ez demo true
shot 08-about --es open ABOUT --ez demo true
adb shell am force-stop $PKG
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity --ez demo true --es selftest "$SELFTEST_PACKS"
for i in $(seq 1 120); do
  sleep 10
  adb logcat -d -s TWT_TEST:* > "$OUT/selftest-log.txt"
  grep -q SELFTEST_DONE "$OUT/selftest-log.txt" && break
done
adb logcat -d > "$OUT/logcat-full.txt"
adb exec-out screencap -p > "$OUT/09-after-selftest.png"
adb shell am start -W -n $PKG/.MainActivity --es open PACKS
sleep 7
adb exec-out screencap -p > "$OUT/10-packs-after-download.png"
grep -E "TWT_TEST|AndroidRuntime|FATAL|F DEBUG|libc|has died|lowmemorykiller|Fatal signal|ANR in|sherpa|natural-voice" "$OUT/logcat-full.txt" | tail -250 > "$OUT/important-log.txt"
cat "$OUT/selftest-log.txt"
exit 0
