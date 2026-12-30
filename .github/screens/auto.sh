#!/bin/bash
# The qualities offered for a 4K, a 1080p and a 720p movie, and Auto on a connection that gets slow and recovers.
. .github/screens/autolib.sh
open "blue lantern"; menu 4K-movie; leave
open "copper sky"; sent "720p movie"; menu 720p-movie; leave
open "long harbor"; sent "1080p movie"; menu 1080p-movie; pick 0; sleep 10; sent "Auto, fast network"; log
net 3mbit; for t in $(seq 11); do sleep 10; sent "slow for $((t*10)) s"; done; shot slowed; menu after-slowing; key $BACK 126; log   # The menu pauses, 126 plays on
net full; for t in $(seq 11); do sleep 20; sent "fast again for $((t*20)) s"; done; shot recovered; log
leave; adb logcat -c; net 2mbit; sleep 2
open "long harbor"; sleep 15; sent "started on a slow network"; shot slow-start; log
net full
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
