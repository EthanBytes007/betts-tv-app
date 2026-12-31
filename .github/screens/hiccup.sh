#!/bin/bash
# The server is away for a moment just when a title starts, again and again, at slightly different moments.
. .github/screens/autolib.sh
adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "copper sky" >/dev/null; sleep 14; key $OK; sleep 9
block() { sudo iptables -I INPUT -p tcp --dport 8096 -j REJECT --reject-with tcp-reset; }
for i in 1 2 3 4 5 6; do
  adb logcat -c
  case $i in 1|2|3) block; key $OK; sleep $((i * 2 + 1));; 4) key $OK; block; sleep 5;; 5) key $OK; sleep 0.4; block; sleep 5;; 6) key $OK; sleep 9; block; sleep 8;; esac
  sudo iptables -D INPUT 1; for t in 1 2 3; do sleep 8; sent "try $i, $((t * 8)) s after"; done; shot "try-$i"
  adb logcat -d | grep -E "Play called|stream info|Video path|Player error|Playback error|stop called|Unable|PlaybackInfo|ExoPlayerImplInternal|retry" | grep -v "image\|Items/" | sed -E 's/^[0-9-]+ ([0-9:.]+) +[0-9]+ +[0-9]+ //; s/^/STEP log /' | cut -c1-190 | head -24
  key $BACK; sleep 7
done
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
