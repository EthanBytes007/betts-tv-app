#!/bin/bash
# Who's watching? on the days with a scene of their own.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M; S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
start() { adb shell am force-stop $A; sleep 4; adb logcat -c; adb shell am start -n $S >/dev/null; sleep 16; }
heard() { echo "STEP $1: $(adb logcat -d | grep -oE "intro[a-z-]*\.wav for [^ ]*: -?[0-9]+|Startup sound .*" | tr '\n' ';')"; }
start; heard "first start"; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
settings() { key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 3; }
adb shell settings put global auto_time 0
settings 6; key $DOWN $DOWN; key $OK; sleep 40; shot beta-on; key $RIGHT $OK; sleep 2; adb logcat -d | grep -iE "Now using look|look on GitHub" | cut -c1-200 | sed "s/^/STEP /"
big() { n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -quality 88 s.jpg; echo "SHOT $n $1"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; }
for d in 2027-03-28 2027-07-04 2027-10-31 2027-11-25; do
  adb shell am force-stop $A; sleep 4; adb shell cmd alarm set-time $(($(date -d "$d 18:00" +%s) * 1000)); sleep 7; adb logcat -c; adb shell am start -n $S >/dev/null; sleep 13; big "$d"; sleep 3; big "$d-later"
  echo "STEP $d: $(adb logcat -d | grep -oE "Startup animation begins.*|Startup animation: .*|has a mistake.*|intro-extras.json for [^ ]*" | sort -u | tr '\n' ';')"
done
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
