#!/bin/bash
# The days around New Year, with the calendar of the TV moved there, and midnight with the app open.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M; S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
adb shell settings put global auto_time 0; echo "STEP time zone: $(adb shell getprop persist.sys.timezone)"
clock() { adb shell cmd alarm set-time $(($(date -d "$1" +%s) * 1000)); sleep 6; echo "STEP the TV says $(adb shell date '+%F_%T_%Z')"; }
for d in "2026-12-29 18:00" "2026-12-29 18:00" "2026-12-30 18:00" "2026-12-31 18:00" "2027-01-01 12:00" "2027-01-02 12:00" "2026-12-31 09:00"; do
  adb shell am force-stop $A; clock "$d"; adb logcat -c; adb shell am start -n $S >/dev/null; sleep 9; shot "${d// /_}"; sleep 6
  echo "STEP $d: $(adb logcat -d | grep -oE "intro.wav for [^ ]*: -?[0-9]+|Startup sound intro.wav.*" | tr '\n' ';')"
done
adb shell am force-stop $A; clock "2026-12-29 23:59:20"; adb shell am start -n $S >/dev/null; sleep 20; shot before-midnight; sleep 40; shot after-midnight
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
