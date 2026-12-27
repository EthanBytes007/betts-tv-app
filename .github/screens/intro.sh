#!/bin/bash
# Records the startup animation: on the first screen, over the home screen, skipped, and turned off.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk
film() { # name seconds: many screenshots in a row, from the moment the app is asked for
  adb shell am force-stop $A; sleep 1; adb logcat -c; adb shell "screenrecord --size 1280x720 --bit-rate 6000000 --time-limit $2 /sdcard/$1.mp4" & sleep 1
  adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; [ -n "$3" ] && { sleep "$3"; adb shell input keyevent $OK; }; wait $!; sleep 1; adb pull -q /sdcard/$1.mp4
  ffmpeg -v error -y -i $1.mp4 -vf "fps=4,scale=320:-1,tile=6x7" -frames:v 1 -q:v 4 s.jpg; n=$((n+1)); echo "SHOT $n film-$1"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
  echo "STEP $1: $(adb logcat -d | grep -oE "Startup animation: .*" | tail -1) sound tracks: $(adb logcat -d | grep -ciE "SoundPool|AudioTrack.*betts")"; }
adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20
film first 12; shot after-first
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot signed-in
film home 14; film again 14; shot after-home; film skipped 9 4; shot after-skip
adb shell input keyevent 3; sleep 3; adb logcat -c; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 8; shot came-back; echo "STEP coming back plays it $(adb logcat -d | grep -c "Startup animation") times"
key $UP $RIGHT $RIGHT $OK; sleep 2; key $DOWN $OK; sleep 2; key $DOWN; shot setting; key $OK; sleep 1; film off 9; shot after-off
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
