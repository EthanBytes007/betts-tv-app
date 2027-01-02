#!/bin/bash
# How far does a whole-library grid (same path as the Movies side-menu link) actually load?
# The test's "Documentaries" library holds ~510 films. The counter should match and scrolling should reach the end.
. .github/screens/autolib.sh
LEFT=21
maxloaded() { adb logcat -d | grep -oE 'itemsLoaded <[0-9]+>' | grep -oE '[0-9]+' | sort -n | tail -1; }
total() { adb logcat -d | grep -oE 'from total <[0-9]+>' | grep -oE '[0-9]+' | tail -1; }

sleep 4; key $LEFT; sleep 2; shot drawer                 # open side menu (focus starts on Home)
key $UP $UP $UP $UP $UP                                    # make sure we're at the top (Home)
key $DOWN $DOWN $DOWN; sleep 1; shot on-library           # Home -> Favorites -> Search -> first library
adb logcat -c; key $OK; sleep 10; shot grid
echo "STEP opened a grid: $(adb logcat -d | grep -c 'buildAdapter cardHeight')   total=$(total)   firstLoad=$(maxloaded)"
for round in $(seq 70); do
  key $DOWN; key $DOWN
  if [ $((round % 8)) -eq 0 ]; then echo "STEP round $round: maxLoaded=$(maxloaded) total=$(total)"; fi
done
key $RIGHT; for r in $(seq 20); do key $DOWN; done; sleep 3; shot grid-bottom
final=$(adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new" | tail -1 | grep -oE "[0-9]+" | paste -sd+ | bc)
echo "STEP true final loaded (last setItems X+Y) = ${final:-?}"
# Now the A-Z letter bar: jump to a letter and see what loads
adb logcat -c; key $LEFT; sleep 1; dump; shot azbar
for r in $(seq 18); do key $DOWN; done; key $OK; sleep 6; dump; shot after-letter
echo "STEP after A-Z jump, setItems: $(adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new, adapter size is [0-9]+" | tail -3 | tr "\n" "|")"
echo "STEP after A-Z jump, triggers: $(adb logcat -d | grep -oE "Loading more items trigger pos <[0-9]+> itemsLoaded <[0-9]+>" | tail -3 | tr "\n" "|")"
echo "STEP FINAL maxLoaded=$(maxloaded) total=$(total)"
adb logcat -d | grep -oE "Loading more items trigger pos <[0-9]+> itemsLoaded <[0-9]+> from total <[0-9]+> with chunkSize <[0-9]+>" | tail -10 | sed 's/^/STEP trig /'
adb logcat -d | grep -oE "Creating items from [0-9]+ existing and [0-9]+ new, adapter size is [0-9]+" | tail -12 | sed 's/^/STEP set /'
adb logcat -d | grep -iE "retrieve|getItems" | grep -iE "error|exception|fail|401|403|500" | tail -6 | cut -c1-170 | sed 's/^/STEP err /'
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught') $(adb logcat -d | grep -c 'FATAL EXCEPTION')"
