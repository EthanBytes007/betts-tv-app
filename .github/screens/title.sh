#!/bin/bash
# A title's page: how it looks, and whether the audio and subtitles picked there are what plays.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
start() { for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done; }
where() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
  echo "STEP $1: $(python3 -c "
import re
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n: g=lambda k:re.search(k+r'=\"([^\"]*)\"',n)[1]; print(g('text'),'|',g('content-desc'),'|',g('class').split('.')[-1],g('bounds'))" | tr '\n' ' ')"; }
plays() { echo "STEP $1: $(adb logcat -d | grep -oE "Audio [0-9]+ was picked on the page|trying to switch audio stream from -?[0-9]+ to -?[0-9]+|skipping setting audio.*|Switching subtitles from .*|Enabling subtitle group.*|Internal player would .*" | tail -${2:-6} | tr '\n' ';')"; }
start; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
open_movie() { key $DOWN; sleep 2; key $OK; sleep 7; for i in $(seq "$1"); do key $RIGHT; done; key $OK; sleep 7; }
open_movie 2; where "opened"; shot copper-sky
key $DOWN; where "down once"; shot audio-selected; key $OK; sleep 2; shot audio-menu; key $DOWN $OK; sleep 2; where "picked"; shot audio-picked
key $DOWN; where "down again"; key $OK; sleep 1; key $DOWN $OK; sleep 2; shot subtitle-picked
key $UP $UP; sleep 1; where "back up"; adb logcat -c; key $OK; sleep 12; shot playing; plays "after play"
key $OK; sleep 2; key $DOWN; sleep 1; shot player-buttons; key $BACK $BACK; sleep 5; shot page-again; where "page again"
adb logcat -c; key $DOWN; key $OK; sleep 1; key $DOWN $OK; sleep 1; key $UP; key $OK; sleep 12; plays "third track"; shot playing-third; key $BACK $BACK; sleep 5; shot page-third
key $DOWN $DOWN $DOWN; sleep 2; where "lower"; key $DOWN; sleep 2; shot cast; key $DOWN; sleep 2; shot similar; key $BACK; sleep 5
key $RIGHT $RIGHT $RIGHT $RIGHT $RIGHT; where "library"; key $OK; sleep 7; shot other-title; where "other title"; key $BACK; sleep 5
key $DOWN; key $OK; sleep 7; shot next-title; key $DOWN; sleep 1; where "next title down"; key $BACK $BACK; sleep 5
key $DOWN $RIGHT $OK; sleep 6; key $OK; sleep 7; shot show; key $DOWN; sleep 1; key $OK; sleep 7; shot episode; key $DOWN; where "episode down"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
