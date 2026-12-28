#!/bin/bash
# Each holiday starts with its own sound, and the everyday look with its own.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M; S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
start() { adb shell am force-stop $A; sleep 4; adb logcat -c; adb shell am start -n $S >/dev/null; sleep 16; }
heard() { echo "STEP $1: $(adb logcat -d | grep -oE "intro[a-z-]*\.wav for [^ ]*: -?[0-9]+|Startup sound .*" | tr '\n' ';')"; }
start; heard "first start"; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
settings() { key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 3; }
adb shell settings put global auto_time 0
settings 6; key $DOWN $DOWN; key $OK; sleep 40; shot beta-on; adb logcat -d | grep -iE "Now using look|look on GitHub" | cut -c1-200 | sed "s/^/STEP /"
for d in 2026-12-31 2027-02-14 2027-03-17 2027-03-28 2027-07-04 2027-10-31 2027-11-25 2027-12-25 2027-01-20; do
  adb shell am force-stop $A; sleep 4; adb shell cmd alarm set-time $(($(date -d "$d 18:00" +%s) * 1000)); sleep 1; adb logcat -c; adb shell am start -n $S >/dev/null; sleep 9; shot "$d"; sleep 8; heard "$(adb shell date +%F | tr -d '\r')"
done
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
