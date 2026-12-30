#!/bin/bash
# What someone picked stays picked when the quality changes, and jumping or leaving meanwhile does no harm.
. .github/screens/autolib.sh
heard() { echo "STEP $1 sound: $(adb logcat -d | grep -oE "main.m3u8[^ ]*AudioStreamIndex=[0-9]+|track [^ ]+ group .* trackType 1 .*isSelected true.*|trying to switch audio stream.*" | sed -E 's/main.m3u8.*(AudioStreamIndex)/asked for \1/' | uniq | tail -4 | tr '\n' ';')"; adb logcat -d | grep -oE "Auto: .*" | sed 's/^/STEP log /'; adb logcat -c; }
open "copper sky"; sent "started"; shot started; heard "started"
to_button "udio"; key $OK; sleep 2; shot audio-menu; key $DOWN $OK; sleep 3; heard "Spanish"
menu lower; pick 2; sleep 9; shot lower; sent "480p with Spanish"; heard "480p"
menu original; pick 1; sleep 10; shot original; sent "original with Spanish"; heard "original"
menu jump; pick 3; sleep 1; key $BACK; key $RIGHT $RIGHT; sleep 1; key $OK; sleep 16; shot jumped; sent "360p, jumped meanwhile"; heard "jumped"
menu twice; pick 1; sleep 0.5; menu twice-again; pick 2; sleep 14; sent "original, then 480p right after"; heard "twice"
menu leave; pick 1; key $BACK $BACK; sleep 8; sent "left meanwhile, so nothing"; shot left; heard "left"
key $OK; sleep 14; sent "played again"; shot again; heard "again"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
