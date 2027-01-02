#!/bin/bash
# How far does a library grid (the side-menu "whole library" path, same as the Movies menu) actually load?
# The test's "Documentaries" library holds ~510 films. Counter should match and scrolling should reach the end.
. .github/screens/autolib.sh
LEFT=21
focus() { for t in $(seq 22); do dump; python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>', open('u.xml').read()):
  if 'focused=\"true\"' in n and re.search(sys.argv[1], n): sys.exit(0)
sys.exit(1)" "$1" && return 0; key "$2"; done; return 1; }
maxloaded() { adb logcat -d | grep -oE 'itemsLoaded <[0-9]+>' | grep -oE '[0-9]+' | sort -n | tail -1; }
total() { adb logcat -d | grep -oE 'from total <[0-9]+>' | grep -oE '[0-9]+' | tail -1; }

sleep 4; key $LEFT; sleep 2; dump; shot drawer
focus 'text="Documentaries"' $DOWN; echo "STEP focused the library entry: $?"
adb logcat -c; key $OK; sleep 9; dump; shot grid
echo "STEP total the grid reports: $(total)   first load: $(maxloaded)"
for round in $(seq 48); do
  key $DOWN; key $DOWN
  if [ $((round % 8)) -eq 0 ]; then echo "STEP round $round: maxLoaded=$(maxloaded) total=$(total)"; fi
done
key $RIGHT; for r in $(seq 16); do key $DOWN; done
sleep 3; shot grid-bottom
echo "STEP FINAL maxLoaded=$(maxloaded) total=$(total)"
echo "=== last load-more triggers"; adb logcat -d | grep -oE "Loading more items trigger pos <[0-9]+> itemsLoaded <[0-9]+> from total <[0-9]+> with chunkSize <[0-9]+>" | tail -10 | sed 's/^/STEP trig /'
echo "=== last setItems"; adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new, adapter size is [0-9]+" | tail -10 | sed 's/^/STEP set /'
echo "=== retrieve errors?"; adb logcat -d | grep -iE "retrieve|getItems|http" | grep -iE "error|exception|fail|401|403|500" | tail -6 | cut -c1-180 | sed 's/^/STEP err /'
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
