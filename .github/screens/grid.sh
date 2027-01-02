#!/bin/bash
# How far does the Movies side-menu grid actually load? The library has ~510 titles; the counter should match and scrolling should reach the end.
. .github/screens/autolib.sh
LEFT=21
focus() { # press $2 until the focused node matches regex $1
  for t in $(seq 22); do dump; python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>', open('u.xml').read()):
  if 'focused=\"true\"' in n and re.search(sys.argv[1], n): sys.exit(0)
sys.exit(1)" "$1" && return 0; key "$2"; done; return 1; }
counter() { dump; python3 -c "
import re; v=[x for x in re.findall(r'text=\"([0-9][0-9,]+)\"', open('u.xml').read())]
print(next((x for x in v if int(x.replace(',',''))>50), '?'))"; }

sleep 4; key $LEFT; sleep 2; dump; shot drawer   # open the side menu
focus 'text="Movies"' $DOWN || focus 'text="Movies"' $UP
echo "STEP found Movies entry: $?"; key $OK; sleep 8; dump; shot grid
echo "STEP counter at top: $(counter)"
adb logcat -c
for round in $(seq 46); do
  key $DOWN; key $DOWN
  if [ $((round % 8)) -eq 0 ]; then echo "STEP round $round counter=$(counter) maxLoaded=$(adb logcat -d | grep -oE 'itemsLoaded <[0-9]+>' | grep -oE '[0-9]+' | sort -n | tail -1)"; fi
done
key $RIGHT; for r in $(seq 20); do key $DOWN; done   # push hard to the very bottom
shot grid-bottom; dump
echo "STEP final counter: $(counter)"
echo "STEP max itemsLoaded seen: $(adb logcat -d | grep -oE 'itemsLoaded <[0-9]+>' | grep -oE '[0-9]+' | sort -n | tail -1)"
adb logcat -d | grep -oE "Loading more items trigger pos <[0-9]+> itemsLoaded <[0-9]+> from total <[0-9]+> with chunkSize <[0-9]+>" | tail -12 | sed 's/^/STEP trig /'
adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new, adapter size is [0-9]+" | tail -12 | sed 's/^/STEP set /'
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
