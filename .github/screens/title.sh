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
tracks() { echo "STEP $1 tracks before the switch:"; adb logcat -d | grep -oE "track [^ ]+ group .* trackType 1 .*" | tail -3 | sed 's/^/STEP   /'; plays "$1" 4; }
back_to_page() { key $BACK $BACK; sleep 5; adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; echo "STEP $1 shows: $(grep -oE 'content-desc="(Version|Audio|Subtitles), [^"]*"' u.xml | tr '\n' ' ')"; }
open_movie 2; shot first
adb logcat -c; key $OK; sleep 9; tracks "nothing picked"
key $OK; sleep 1; key $DOWN; sleep 1; key $RIGHT $RIGHT $RIGHT $RIGHT; sleep 1; shot player-audio-button; adb logcat -c; key $OK; sleep 2; shot player-audio-menu; key $DOWN $OK; sleep 4; tracks "Spanish picked in the player"
key $BACK; back_to_page "page after the player"; shot page-after-player
adb logcat -c; key $DOWN $OK; sleep 1; key $DOWN $OK; sleep 1; key $UP $OK; sleep 9; tracks "commentary picked on the page"; back_to_page "page after commentary"
key $DOWN $DOWN; key $OK; sleep 1; key $UP $UP $UP $OK; sleep 1; key $UP $UP $OK; adb logcat -c; sleep 9; shot no-subtitles; tracks "subtitles off"; back_to_page "page after off"
key $DOWN $DOWN $DOWN; sleep 3; where cast; shot cast; key $DOWN; sleep 3; where similar; shot similar; key $BACK; sleep 5
key $DOWN; key $LEFT; sleep 1; where "library"; key $OK; sleep 7; shot versions; key $DOWN; sleep 1; where "version"; key $OK; sleep 2; shot version-menu; key $DOWN $OK; sleep 4; where "after version"; shot version-picked
key $UP; key $OK; sleep 9; back_to_page "page after the other version"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
