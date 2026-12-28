#!/bin/bash
# The side menu from every page, the Favorites page, and that Left never surprises anyone.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
look() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
cat > where.py <<'P'
import xml.etree.ElementTree as E
r=E.parse('u.xml').getroot(); a=list(r.iter('node'))
f=[n for n in a if n.get('focused')=='true']; f=[n for n in f if not any(c.get('focused')=='true' for c in n.iter('node') if c is not n)]
w=lambda n:' '.join(x for c in n.iter('node') for x in (c.get('content-desc'),c.get('text')) if x)[:60]
print('MENU' if any(n.get('text')=='Switch profile' for n in a) else 'page',', selected:','; '.join(w(n)+' '+n.get('bounds') for n in f))
P
where() { look; echo "STEP $1: $(python3 where.py)"; }
home() { adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 15; key $OK; sleep 14; }
for try in 1 2 3 4; do adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot home
key $LEFT; sleep 2; where "Left on the first banner title"; shot menu-home
key $RIGHT; sleep 2; where "Right closes it"
key $RIGHT $RIGHT $RIGHT; sleep 1; key $LEFT $LEFT; sleep 1; where "Left on a later title goes back a title"
key $DOWN; sleep 3; where "first library card"; key $LEFT; sleep 2; where "Left on it"; key $BACK; sleep 2; where "Back closes it"
home; key $DOWN; sleep 2; key $RIGHT $RIGHT $RIGHT; adb shell input keyevent $LEFT $LEFT $LEFT $LEFT $LEFT $LEFT; sleep 2; where "rushing back to the start"; key $LEFT; sleep 2; where "one more"; key $DOWN $DOWN; sleep 1; where "two down"; key $BACK; sleep 2; home
key $LEFT; sleep 2; key $DOWN $OK; sleep 7; where "favorites, still empty"; shot favorites-empty
key $UP; sleep 1; key $LEFT $LEFT; sleep 1; where "at the menu button"; key $OK; sleep 2; where "menu from its button"; shot menu-favorites
key $DOWN $DOWN; sleep 1; where "first library"; key $OK; sleep 7; where "library opened"; shot library
key $RIGHT; sleep 1; key $LEFT; sleep 1; where "back at the first poster"; key $LEFT; sleep 2; where "menu from the library"; shot menu-library; key $BACK; sleep 2
key $OK; sleep 7; where "title page"; key $RIGHT $RIGHT; sleep 1; key $OK; sleep 3; shot hearted; key $LEFT; sleep 1; key $LEFT; sleep 1; where "at Play"; key $LEFT; sleep 2; where "menu from the title page"; shot menu-title
key $DOWN; sleep 1; where "one down"; key $BACK; sleep 1; key $LEFT; sleep 2; key $DOWN; sleep 1; where "one down again"; key $OK; sleep 8; where "favorites"; shot favorites
key $OK; sleep 7; shot favorite-opened; key $BACK; sleep 5; where "back on the favorite"
home; key $LEFT; sleep 2; key $DOWN $DOWN $DOWN $OK; sleep 7; where "library straight from home"; shot second-library; key $BACK; sleep 5; where "Back from a library goes home"; shot home-again
home; key $LEFT; sleep 2; key $DOWN $DOWN $OK; sleep 7; where "search"; shot search
home; where "home once more"; key $OK; sleep 9; key $LEFT; sleep 2; where "Left while playing"; shot playing; home
adb shell dumpsys gfxinfo $A reset >/dev/null; for i in 1 2 3 4 5 6; do key $LEFT; sleep 1; key $BACK; sleep 1; done; echo "STEP opening and closing 6 times: $(adb shell dumpsys gfxinfo $A | grep -E 'Total frames|Janky frames:|50th perc|90th perc' | sed 's/^ *//' | tr '\n' ';')"
echo "STEP memory: $(adb shell dumpsys meminfo $A | grep -E 'TOTAL PSS' | sed 's/  */ /g')"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
