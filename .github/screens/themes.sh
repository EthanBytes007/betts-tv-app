#!/bin/bash
# An administrator picks a theme in the settings. Someone else does not find it there.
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
A=tv.betts.app; again() { adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 16; adb shell input keyevent $OK; sleep 10; }
picker() { key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; [ -n "$1" ] && shot "$1"; key $DOWN $DOWN; sleep 1; key $OK; sleep 3; }
picker settings; shot picker
key $DOWN $OK; sleep 4; shot picked-everyday; key $BACK $BACK; sleep 3; shot everyday-home
key $DOWN $DOWN; sleep 3; key $OK; sleep 6; shot everyday-library; key $BACK; sleep 4
again; shot everyday-after-restart
picker; shot picker-remembers; key $DOWN $OK; sleep 4; shot picked-newyear; key $BACK $BACK; sleep 4; shot newyear-home; key $DOWN $DOWN; sleep 3; key $OK; sleep 6; shot newyear-library; key $BACK; sleep 4; again; shot newyear-after-restart; picker
key $UP $UP $UP $UP $OK; sleep 4; shot automatic; key $BACK $BACK; sleep 3; shot automatic-home; again; shot automatic-after-restart
key $UP $LEFT $OK; sleep 9; shot who; key $RIGHT $OK; sleep 4; adb shell input text "guest1234"; sleep 1; key $ENTER; sleep 16; key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; shot guest-settings
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
