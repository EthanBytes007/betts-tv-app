#!/bin/bash
# Signs in from scratch with Enter pressed twice, and checks that the home screen has its libraries.
n=0
shot() { n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 62 s.jpg; echo "SHOT $n $1"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; echo "FOCUS $(adb shell dumpsys window | grep -m1 mCurrentFocus)"
  if adb logcat -d | grep -qE "ACRA caught|FATAL EXCEPTION"; then
    echo "APP CRASHED before $1"; adb logcat -d | grep -m1 -A40 -E "ACRA caught|FATAL EXCEPTION" | cut -c1-220 | sed 's/^/CRASH /'; exit 1
  fi
  if ! adb shell dumpsys window | grep mFocusedApp | grep -q tv.betts.app; then
    echo "APP CLOSED at $1"; adb logcat -d | grep -A30 -E "ACRA caught|FATAL EXCEPTION" | cut -c1-220 | sed 's/^/CRASH /' | head -60; exit 1
  fi; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 1.2; done; }
UP=19 DOWN=20 LEFT=21 RIGHT=22 OK=23 BACK=4 ENTER=66
adb root; sleep 4; adb wait-for-device; adb logcat -G 16M
adb shell settings put global auto_time 0; adb shell settings put secure show_ime_with_hard_keyboard 0
adb install -g out/betts-tv.apk
for try in 1 2 3 4 5 6; do
  adb shell pm clear tv.betts.app >/dev/null; adb shell am start -n tv.betts.app/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 12
  key $OK; sleep 3; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 10; key $RIGHT $OK; sleep 4
  adb shell input text "test1234"; sleep 1; adb shell input keyevent $ENTER $ENTER; sleep 14
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
  echo "STEP $try: $(grep -o 'text="[^"][^"]*"' u.xml | tr '\n' ' ' | cut -c1-200)"; [ $try -le 2 ] && shot "try-$try"
done
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
adb logcat -d | grep -A45 -E "ACRA caught" | cut -c1-230 | head -90 | sed 's/^/STEP log /'
