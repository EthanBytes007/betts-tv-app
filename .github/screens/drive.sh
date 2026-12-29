#!/bin/bash
# Uses the app the way a person with a remote would, taking a picture after each step.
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
key $RIGHT $RIGHT; sleep 2; shot next-title
key $DOWN; sleep 3; shot rows
key $OK; sleep 1; shot library-opening; sleep 7; shot library
key $RIGHT $RIGHT $DOWN; sleep 2; shot library-second-row
key $UP $UP; sleep 1; shot library-toolbar
key $OK; sleep 2; shot library-menu
key $BACK $BACK; sleep 5; shot rows-again
key $DOWN $DOWN; sleep 3; shot lower-rows
key $UP $UP $UP; sleep 3; shot back-to-banner
key $UP; sleep 1; shot toolbar
key $DOWN; sleep 1; key $LEFT; sleep 2; shot menu; key $RIGHT; sleep 2; shot banner-again
key $OK; sleep 9; shot playing
key $DOWN; sleep 2; shot player-controls
key $DOWN; sleep 1; shot player-play-button
key $DOWN $DOWN; key $RIGHT $RIGHT $RIGHT; shot player-right-buttons; key $OK; sleep 2; shot player-menu
key $BACK; sleep 1; shot player-after-menu
for try in 1 2 3 4; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q "More info" && break; key $BACK; sleep 4; done; shot returned
key $RIGHT $OK; sleep 5; shot details
key $RIGHT; sleep 1; shot details-round-button
key $DOWN; sleep 2; shot details-cast
key $BACK; sleep 3; key $DOWN $DOWN; sleep 2; key $BACK; sleep 2; shot back-opens-banner
key $UP $LEFT $OK; sleep 7; key $UP; sleep 1; key $OK; sleep 4; shot new-year-signin
key $OK $OK $OK $OK $OK $OK $OK $OK; sleep 6; shot theatre-signin
signin() { # from the star button: choose the first profile and see that the home screen opens
  adb logcat -c; adb shell input keyevent $DOWN; sleep 2; adb shell input keyevent $OK; sleep 7
  if adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -q MainActivity; then echo "SIGNIN $1 ok"; else
    echo "SIGNIN $1 FAILED"; shot "signin-$1-failed"; adb logcat -d --pid="$(adb shell pidof tv.betts.app)" | grep -viE "GC freed|HWUI|Choreographer" | cut -c1-200 | tail -30 | sed 's/^/CRASH /'; fi; }
for try in 1 2 3 4 5 6 7 8; do
  signin $try
  [ $try = 8 ] || { key $UP; sleep 1; key $LEFT $OK; sleep 7; key $UP; sleep 2; }
done
sleep 4; shot theatre-home
key $DOWN; sleep 3; shot theatre-rows
key $DOWN $DOWN; sleep 1; key $OK; sleep 5; shot theatre-episode; key $RIGHT $RIGHT; sleep 1; shot theatre-episode-buttons
# After a fresh start the banner's button should be selected, whichever loads first
for try in 1 2 3 4 5 6 7 8 9 10 11 12; do
  adb shell am force-stop tv.betts.app; sleep 4; adb shell am start -n tv.betts.app/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 13; key $OK; sleep 9
  adb exec-out screencap -p > f.png; light=$(convert f.png -crop 20x20+110+674 -resize 1x1 -colorspace Gray -format '%[fx:int(100*u)]' info:)
  if [ "$light" -gt 85 ]; then echo "SIGNIN start $try: banner selected"; else echo "SIGNIN start $try: NOT selected ($light)"; shot "start-$try"; fi
done
adb shell pidof tv.betts.app && echo "STILL RUNNING"
