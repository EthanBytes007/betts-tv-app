#!/bin/bash
# The startup animation of every holiday, filmed on its day, and Quit in the settings.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M; S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
adb shell settings put global auto_time 0
adb shell am start -n $S >/dev/null; sleep 20
for d in ${DAYS:-2027-01-20 2027-07-04 2027-01-20 2027-07-04 2027-10-31 2027-07-04}; do
  adb shell am force-stop $A; adb shell cmd alarm set-time $(($(date -d "$d 18:00" +%s) * 1000)); sleep 6; adb logcat -c
  adb shell "screenrecord --size 1280x720 --bit-rate 8000000 --time-limit 11 /sdcard/f.mp4" & sleep 1; adb shell am start -n $S >/dev/null; wait $!; sleep 4; n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -resize 960x s.jpg; echo "SHOT $n scene-$d"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; adb pull -q /sdcard/f.mp4
  ffmpeg -v error -y -i f.mp4 -vf "fps=3,scale=480:-1,tile=5x6" -frames:v 1 -q:v 4 s.jpg; n=$((n+1)); echo "SHOT $n $d"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
  echo "STEP $d: $(adb logcat -d | grep -oE "Startup animation begins.*|Startup animation: .*|holiday's startup.*|look on.*" | tr '\n' ';')"
done
adb shell cmd alarm set-time $(($(date +%s) * 1000)); adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 18
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; for i in 1 2 3 4 5 6 7 8; do key $DOWN; done; sleep 1; n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -resize 960x s.jpg; echo "SHOT $n quit"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
echo "STEP before: process $(adb shell pidof $A)"; adb logcat -c; adb shell input keyevent $OK; sleep 5; echo "STEP after Quit: process '$(adb shell pidof $A)', in front: $(adb shell dumpsys window | grep mCurrentFocus | grep -oE '[a-z.]+/[A-Za-z.]+')"
adb shell am start -n $S >/dev/null; sleep 14; echo "STEP opened again: $(adb logcat -d | grep -oE "Startup animation: .*" | tail -1)"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
