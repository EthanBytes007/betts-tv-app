#!/bin/bash
# Checks where the selection ends up when moving back to the top of a page.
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
where() { # what is selected now, and where it is
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
  echo "STEP $1: $(python3 -c "
import re
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n: g=lambda k:re.search(k+r'=\"([^\"]*)\"',n)[1]; print(g('text'),g('content-desc'),g('resource-id').split('/')[-1],g('class').split('.')[-1],g('bounds'))")"; }
fast() { adb shell input keyevent "$@"; }
key $DOWN; sleep 2; key $OK; sleep 7; key $DOWN $RIGHT $OK; sleep 7; where opened; shot title-top
for try in 1 2 3; do
  key $DOWN $DOWN $DOWN $DOWN; sleep 2; where "$try bottom"; [ $try = 1 ] && shot title-bottom
  key $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT; sleep 1; where "$try bottom right"
  fast $UP $UP; sleep 2; where "$try after 2 quick ups"
  fast $UP $UP $UP; sleep 2; where "$try after 3 more"; shot "title-back-$try"
  key $DOWN; sleep 1
done
key $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT; sleep 1; where "top row, all the way right"; key $LEFT $LEFT $LEFT $LEFT $LEFT $LEFT; sleep 1; where "and back left"
key $DOWN $DOWN $DOWN; sleep 1
for i in 1 2 3 4 5 6; do adb shell input keyevent --longpress $UP; done; sleep 2; where "held up"; shot held-up
sleep 1; key $UP; sleep 1; where "one more press"
key $BACK; sleep 6; key $DOWN; sleep 1; where library; key $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT; sleep 1; where "library all the way right"; fast $UP $UP $UP; sleep 2; where "library after quick ups"; shot library-top; sleep 1; key $UP; sleep 1; where "library one more press"
adb shell pidof tv.betts.app && echo "STILL RUNNING"
