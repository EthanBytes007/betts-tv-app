#!/bin/bash
# A jump on a slow network, where Auto changes the quality while it still loads. It has to go on at the new place.
# Also a pick of the sound right after a pick of the quality.
. .github/screens/autolib.sh
open "long harbor"; menu start; pick 0; sleep 12; sent "Auto"
net 1mbit; sleep 2; key $RIGHT; for i in $(seq 11); do key $RIGHT; done; sleep 1; key $OK
for t in $(seq 9); do sleep 10; sent "jumped, $((t*10)) s after"; done; shot jumped; log
adb logcat -d | grep -E "Trying to seek" | sed -E 's/^.{18} *[0-9]+ *[0-9]+ //; s/^/STEP log /' | tail -5
net full; leave; adb logcat -c
open "copper sky"; to_button "udio"; key $OK; sleep 2; key $BACK; sleep 6
net 2mbit; menu quality; pick 3; sleep 0.5; to_button "udio"; key $OK; sleep 1; key $DOWN $OK; net full; sleep 25; sent "360p or lower, with the other sound"; shot sound; log
adb logcat -d | grep -E "trying to switch audio" | sed -E 's/^.{18} *[0-9]+ *[0-9]+ //; s/^/STEP log /' | tail -4
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
