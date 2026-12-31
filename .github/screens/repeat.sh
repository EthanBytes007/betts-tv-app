#!/bin/bash
# The server is away for a moment or for good when a title starts, and many titles in a row leave nothing behind.
. .github/screens/autolib.sh
page() { adb shell am start -a com.google.android.gms.actions.SEARCH_ACTION -p $A --es query "$1" >/dev/null; sleep 14; key $OK; sleep 9; }
mem() { adb shell dumpsys meminfo $A > m.txt; echo "STEP memory $1: $(grep -m1 -oE 'TOTAL PSS: +[0-9]+' m.txt | tr -s ' ') kB, $(grep -oE '(Activities|Views|ViewRootImpl): +[0-9]+' m.txt | tr -s ' ' | tr '\n' ' ')java $(grep -m1 'Java Heap' m.txt | awk '{print $3}'), native $(grep -m1 'Native Heap:' m.txt | awk '{print $3}')"; }
page "copper sky"
key $OK; sleep 10; key $BACK; sleep 5; mem "after 1"
for i in $(seq 5); do key $OK; sleep 7; key $BACK; sleep 4; [ $((i % 5)) = 0 ] && mem "after $((i+1))"; done
sent "nothing should play"
# Away for a moment
P=$(docker inspect -f '{{.State.Pid}}' jf); adb logcat -c
sudo iptables -I INPUT -p tcp --dport 8096 -j REJECT --reject-with tcp-reset; key $OK; sleep 4; shot away; sudo iptables -D INPUT 1; sleep 14; sent "server was away for a moment"; shot back-again; key $BACK; sleep 5
# Away for good
page "copper sky"
sudo iptables -I INPUT -p tcp --dport 8096 -j REJECT --reject-with tcp-reset; key $OK; for i in 1 2 3 4 5 6; do sleep 4; shot "gone-$i"; done; sudo iptables -D INPUT 1
echo "STEP log $(adb logcat -d | grep -cE 'Unable to get stream info') failed requests"; sleep 5; page "copper sky"; key $OK; sleep 12; sent "and playing works again"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
