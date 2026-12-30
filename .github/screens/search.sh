#!/bin/bash
# The search page: before typing, results, nothing found, and coming back to the same title.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
field() { for i in 1 2 3 4 5 6; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; grep -q 'class="android.widget.EditText"[^>]*focused="true"' u.xml && return; key "$1"; done; echo "STEP couldn't get to the field"; }
where() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
  echo "STEP $1: $(python3 -c "
import re
t=open('u.xml').read(); out=[]
i=t.find('focused=\"true\"')
for m in re.finditer(r'<node [^>]*>',t):
    n=m[0]
    if 'focused=\"true\"' in n and 'ComposeView' not in n:
        words=re.findall(r'text=\"([^\"]+)\"',t[m.start():m.start()+2500])[:2]
        out.append(re.search(r'class=\"([^\"]*)\"',n)[1].split('.')[-1]+' '+re.search(r'bounds=\"([^\"]*)\"',n)[1]+' '+' / '.join(words))
print('; '.join(out))") | keyboard $(adb shell dumpsys input_method | grep -oE 'mInputShown=\w+' | head -1)"; }
clean() { key 123; for i in $(seq 25); do echo 67; done | xargs adb shell input keyevent; sleep 2; }
for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
key $UP $UP; key $RIGHT $RIGHT; key $OK; sleep 6; where "search opened"; shot opened
key $BACK; sleep 2; where "after one Back"; shot after-back
if ! grep -q "Movies, shows, people" u.xml; then key $UP $UP $RIGHT $RIGHT $OK; sleep 6; key $DOWN; where "search again"; fi
key $DOWN; sleep 2; where "down to just added"; shot just-added
key $RIGHT $RIGHT $OK; sleep 8; shot opened-from-just-added; key $BACK; sleep 6; where "back on just added, third card"; shot back-on-just-added
field $UP; where "up to the field"; shot field
adb shell input text "e"; sleep 5; shot typing; key $ENTER; sleep 6; where "submitted e"; shot results
key $RIGHT $RIGHT; where "third movie"; key $DOWN; sleep 2; where "next row"; shot row-2; key $DOWN; sleep 2; where "row 3"; shot row-3; key $DOWN; sleep 2; where "row 4"; shot row-4
key $RIGHT; where "before opening"; key $OK; sleep 8; shot opened-result; key $BACK; sleep 6; where "back, same card"; shot back-on-results
adb shell input keyevent $UP $UP $UP $UP $UP $UP; sleep 3; where "quick ups"; shot top
# A slow virtual TV can miss one of them
key $UP; field $DOWN
clean; adb shell input text "zzqqx"; key $ENTER; sleep 6; where "nothing found"; shot nothing
key $OK; sleep 2; where "change search"; clean; sleep 2; shot recent
adb shell input text "night"; key $ENTER; sleep 6; where "night"; shot night
adb shell iptables -I OUTPUT -d 10.0.2.2 -p tcp --dport 8096 -j REJECT; field $UP; sleep 1; clean; adb shell input text "kim"; key $ENTER; sleep 25; where "no server"; shot failed
adb shell iptables -D OUTPUT -d 10.0.2.2 -p tcp --dport 8096 -j REJECT; sleep 3; key $OK; sleep 8; where "tried again"; shot people
key $OK; sleep 7; shot person; key $BACK; sleep 5; where "back on the person"
field $UP; clean; key $DOWN; sleep 2; where "recent searches"; shot recents; key $OK; sleep 6; where "picked a recent one"; shot recent-picked
field $UP; clean; key $DOWN; for i in 1 2 3 4 5 6; do key $RIGHT; done; where "clear"; key $RIGHT $RIGHT $OK; sleep 3; where "cleared"; shot cleared
adb logcat -d | grep -oE "Search (card|goes|asks|opens|results).*" | sed "s/^/STEP log /" | head -60
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
