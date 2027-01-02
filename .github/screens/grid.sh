#!/bin/bash
# Fast scrolling (holding the d-pad) through a ~1200-title library. Does the batch loader keep up, or stall partway?
. .github/screens/autolib.sh
LEFT=21
maxloaded() { adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new" | tail -1 | grep -oE "[0-9]+" | awk '{t+=$1} END{print t}'; }
total() { adb logcat -d | grep -oE 'from total <[0-9]+>' | grep -oE '[0-9]+' | tail -1; }
burst() { adb shell "for i in \$(seq $1); do input keyevent 20; done"; }   # rapid DOWN, on-device, no gaps

sleep 4; key $LEFT; sleep 2; key $UP $UP $UP $UP $UP; key $DOWN $DOWN $DOWN; sleep 1
adb logcat -c; key $OK; sleep 10; shot grid
echo "STEP grid opened: $(adb logcat -d | grep -c 'buildAdapter cardHeight')  total=$(total)"
for b in 1 2 3 4 5 6 7 8 9 10; do
  burst 40; sleep 4                    # fast scroll, then let any in-flight load settle
  echo "STEP burst $b: loaded=$(maxloaded) total=$(total)"
done
sleep 3; shot grid-after-fast
echo "STEP after fast scroll: loaded=$(maxloaded) of total=$(total)"
# Now nudge slowly to see if it resumes loading after a fast-scroll stall
key $DOWN $DOWN $UP $DOWN $DOWN; sleep 3
echo "STEP after a few slow nudges: loaded=$(maxloaded)"
adb logcat -d | grep -oE "Loading more items trigger pos <[0-9]+> itemsLoaded <[0-9]+> from total <[0-9]+>" | tail -8 | sed 's/^/STEP trig /'
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
