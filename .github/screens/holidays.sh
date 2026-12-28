#!/bin/bash
# Every holiday on the sign-in and home screen, and "Who's watching?" each time the app starts.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
start() { adb shell am force-stop $A; sleep 4; adb logcat -c; adb shell am start "$@" >/dev/null; sleep 16; }
on() { adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -oE '(StartupActivity|MainActivity)' | head -1; }
S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
start -n $S; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; echo "STEP signed in: $(on)"
start -n $S; echo "STEP opened again: $(on)"; shot asks; key $OK; sleep 10; echo "STEP picked the first one, no password: $(on)"; shot picked
key 3; sleep 4; adb shell am start -n $S >/dev/null; sleep 7; echo "STEP back from another app: $(on)"
ID=$(curl -s "http://127.0.0.1:8096/Items?recursive=true&includeItemTypes=Movie&limit=1&api_key=${API_KEY:-}" | grep -oE '"Id":"[0-9a-f]+"' | head -1 | cut -d'"' -f4); echo "item $ID"
adb shell am force-stop $A; adb shell am start -a android.intent.action.SEARCH -n $S --es query night >/dev/null; sleep 14; echo "STEP a search from outside: $(on)"; key $OK; sleep 12; echo "STEP then: $(on)"; shot search-from-outside
# Beta updates on, for the beta looks from GitHub
adb shell am force-stop $A; sleep 3; P=/data/data/$A/shared_prefs; U=$(adb shell stat -c %U /data/data/$A | tr -d '\r')
printf '<?xml version="1.0" encoding="utf-8"?>\n<map>\n    <boolean name="beta" value="true" />\n</map>\n' > beta.xml
adb push -q beta.xml $P/betts_channel.xml; adb shell "chown $U:$U $P/betts_channel.xml; chmod 660 $P/betts_channel.xml; restorecon -F $P/betts_channel.xml; ls -lZ $P/betts_channel.xml"
start -n $S; key $OK; sleep 25; adb logcat -d | grep -iE "Now using look|looks from GitHub|look on GitHub" | tail -3 | cut -c1-200 | sed "s/^/STEP /"
start -n $S; key $UP; sleep 1; shot star
for h in newyear valentines stpatricks easter july4 halloween thanksgiving christmas orbit; do
  key $OK; sleep 7; shot "$h"
  case $h in valentines|easter|halloween|thanksgiving) key $DOWN; key $OK; sleep 12; shot "$h-home"; key $DOWN; sleep 3; shot "$h-rows"; key $BACK; sleep 2; key $UP $LEFT $OK; sleep 8; key $UP; sleep 1;; esac
done
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
