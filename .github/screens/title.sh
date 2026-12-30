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
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
on_page() { dump; grep -qE 'content-desc="(Audio|Video), ' u.xml; }
back_to_page() { for try in 1 2 3; do key $BACK; sleep 4; on_page && break; done; echo "STEP $1 shows: $(grep -oE 'content-desc="(Version|Audio|Subtitles), [^"]*"' u.xml | tr '\n' ' ')"; }
to() { # moves down or up to the line that starts with this
  for try in 1 2 3 4 5 6; do dump; python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n and re.search(r'content-desc=\"'+sys.argv[1],n): sys.exit(0)
sys.exit(1)" "$1" && return; key "$2"; done; echo "STEP couldn't get to $1"; }
play() { key $UP $UP $UP; sleep 1; on_page || { echo "STEP lost the page"; }; to_play; adb logcat -c; key $OK; sleep 10; }
to_play() { for try in 1 2 3 4; do dump; python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if 'focused=\"true\"' in n:
        y=int(re.search(r'bounds=\"\[\d+,(\d+)',n)[1]); sys.exit(0 if 280<y<440 else 1)
sys.exit(1)" && return; key $DOWN; done; }
open_movie 2; shot first
adb logcat -c; key $OK; sleep 9; tracks "nothing picked"
key $OK; sleep 1; key $DOWN; sleep 1; key $RIGHT $RIGHT $RIGHT $RIGHT; sleep 1; adb logcat -c; key $OK; sleep 2; shot player-audio-menu; key $DOWN $OK; sleep 4; tracks "Spanish picked in the player"
back_to_page "page after the player"; shot page-after-player
to Audio $DOWN; key $OK; sleep 1; key $DOWN $OK; sleep 1; play; tracks "commentary picked on the page"; back_to_page "page after commentary"
to Subtitles $DOWN; key $OK; sleep 1; key $UP $UP $UP $OK; sleep 1; play; shot no-subtitles; tracks "subtitles off"; back_to_page "page after off"
to Subtitles $DOWN; key $DOWN; sleep 3; where cast; shot cast; key $DOWN; sleep 3; where similar; shot similar; key $BACK; sleep 5
key $DOWN; key $LEFT; sleep 1; key $OK; sleep 7; shot versions; to Version $DOWN; key $OK; sleep 2; shot version-menu; key $DOWN $OK; sleep 4; where "after version"; shot version-picked
play; shot version-playing; where "version playing"; adb logcat -d | grep -iE "Playback|MediaSource|player error|Exception" | cut -c1-220 | tail -12 | sed "s/^/STEP log /"; key $BACK; sleep 5; shot version-back; on_page && echo "STEP page after the other version shows: $(grep -oE 'content-desc="(Version|Audio|Video|Subtitles), [^"]*"' u.xml | tr "\n" " ")"; where "after version back"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
