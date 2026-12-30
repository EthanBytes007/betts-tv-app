#!/bin/bash
# Updates twice: with the question about opening again answered yes, and later with it turned off. Started by beta-test.yaml.
. .github/screens/lib.sh
A=tv.betts.app; H=.github/screens/github.py; adb logcat -G 16M
snap() { n=$((n+1)); adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 70 s.jpg; echo "SHOT $n $1"; base64 -w 3000 s.jpg | sed 's/^/IMG /'; }
version() { adb shell dumpsys package $A | grep -m1 versionName | tr -d ' \r'; }
front() { adb shell dumpsys window | grep -m1 mCurrentFocus | grep -oE '[a-z.]+/[A-Za-z.]+' ; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml; }
see() { for i in $(seq "${2:-12}"); do dump; grep -qF "$1" u.xml && { echo "STEP sees: $1"; return 0; }; sleep 2; done; echo "STEP DOESN'T SEE: $1 (in front: $(front))"; snap missing; return 1; }
start() { for try in 1 2 3; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 16; front | grep -q $A && break; done; }
home() { dump; for i in 1 2 3; do grep -q 'tester' u.xml && ! grep -q "Favorites" u.xml && { key $OK; sleep 14; dump; }; done; }
answer() { see "Update" 10; echo "STEP Android asks in $(front)"; snap "android-asks-$1"; dump; python3 - <<'PY' > at
import re
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if re.search(r'text="(Update|Install)"',n) and 'clickable="true"' in n:
        a=[int(v) for v in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',n).groups()]; print((a[0]+a[2])//2,(a[1]+a[3])//2); break
PY
  adb shell input tap $(cat at); }
adb install -g old.apk; adb shell appops set $A REQUEST_INSTALL_PACKAGES allow; adb shell appops set $A SYSTEM_ALERT_WINDOW default; echo "STEP installed: $(version)"
start; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; snap home
python3 $H versions normal next.apk 1.7.0 2000014; start; home; see "1.7.0 is ready"; snap change-log
key $OK; see "Open again after updates?"; snap question; key $OK; sleep 6; echo "STEP the setting: $(front)"; snap the-setting
adb shell appops set $A SYSTEM_ALERT_WINDOW allow; key $BACK; sleep 5; echo "STEP back in: $(front)"; answer first
for i in $(seq 30); do sleep 2; [ "$(version)" = "versionName=1.7.0" ] && break; done; sleep 12
echo "CHECK first update: $(version), in front: $(front)"; snap after-first
adb logcat -d | grep -E "Opening again after|Background activity" | cut -c1-260 | tail -4 | sed 's/^/STEP log /'
home; sleep 3; snap home-again; echo "STEP signed in: $(grep -c Favorites u.xml)"
adb shell appops set $A SYSTEM_ALERT_WINDOW deny; python3 $H versions normal last.apk 1.7.1 2000016; start; home; see "1.7.1 is ready"; snap second-change-log
key $OK; sleep 4; dump; grep -q "Open again after updates?" u.xml && echo "CHECK asked only once: NO" || echo "CHECK asked only once: yes"; answer second
for i in $(seq 30); do sleep 2; [ "$(version)" = "versionName=1.7.1" ] && break; done; sleep 12
echo "CHECK second update: $(version), in front: $(front)"
adb shell pm install -r last.apk >/dev/null 2>&1; adb shell appops set $A SYSTEM_ALERT_WINDOW allow; adb install -r last.apk >/dev/null; sleep 8; echo "CHECK stays closed after an install from a computer: in front $(front)"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
