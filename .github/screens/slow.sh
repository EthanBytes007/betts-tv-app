#!/bin/bash
# Starts the app slowly, over and over, and checks that Play ends up selected. Also opens the settings,
# where the selection has to stay put.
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
adb shell am start -n tv.betts.app/org.jellyfin.androidtv.ui.startup.StartupActivity; sleep 12; shot start
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12; shot server
key $RIGHT; sleep 1; shot profiles; key $OK; sleep 4; shot signin
adb shell input text "test1234"; key $ENTER; sleep 16; shot home-banner
A=tv.betts.app
lit() { adb exec-out screencap -p > f.png; convert f.png -crop 20x20+110+674 -resize 1x1 -colorspace Gray -format '%[fx:int(100*u)]' info:; }
good=0
for try in $(seq 9); do
  adb shell am force-stop $A; adb shell cmd package compile --reset $A >/dev/null; adb shell 'echo 3 > /proc/sys/vm/drop_caches'
  adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 16; key $OK; sleep 18 # Picks the profile first
  light=$(lit); if [ "$light" -gt 85 ]; then good=$((good+1)); else echo "STEP start $try: NOT selected ($light)"; shot "slow-$try"; fi
done
echo "STEP $good of 9 slow starts had Play selected"
key $UP; sleep 2; shot toolbar; key $RIGHT $RIGHT $RIGHT $OK; sleep 4; shot settings; key $DOWN $DOWN; sleep 2; shot settings-down; key $BACK; sleep 3; shot settings-closed
key $DOWN $DOWN; sleep 3; shot rows; key $BACK; sleep 3; shot back-to-banner
