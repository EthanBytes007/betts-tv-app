#!/bin/bash
# Measures how smoothly the app draws, how much memory it takes and how fast it starts.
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
frames() { echo "STEP $1: $(adb shell dumpsys gfxinfo $A | grep -E 'Total frames|Janky frames:|50th perc|90th perc|50th gpu|90th gpu' | sed 's/^ *//' | tr '\n' ';')"; }
memory() { echo "STEP memory $1: $(adb shell dumpsys meminfo $A | grep -E 'TOTAL PSS|Graphics:|Native Heap:' | sed 's/  */ /g' | tr '\n' ';')"; }
fresh() { adb shell dumpsys gfxinfo $A reset >/dev/null; }
sleep 10
for i in 1 2 3; do fresh; sleep 15; frames "banner $i"; done; memory banner; shot perf-banner
key $DOWN; sleep 3; fresh; for i in 1 2 3; do key $DOWN $DOWN $UP $UP; done; frames "home rows"
key $OK; sleep 6; fresh; for i in 1 2 3; do key $DOWN $UP $RIGHT $LEFT; done; frames library
key $OK; sleep 6; fresh; for i in 1 2 3; do key $DOWN $UP; done; frames "title page"; memory "title page"; key $BACK $BACK; sleep 4; memory "back home"
for i in 1 2 3 4 5; do adb shell am force-stop $A; sleep 3; echo "STEP start $i: $(adb shell am start -W -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity | grep -E 'TotalTime' | tr '\n' ' ')"; sleep 8; done
