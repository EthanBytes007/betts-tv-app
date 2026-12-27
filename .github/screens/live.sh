#!/bin/bash
# Changes the look and publishes a new version while an older app is installed.
. .github/screens/lib.sh
A=tv.betts.app; open_app() { adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep "${1:-22}"; }
version() { adb shell dumpsys package $A | grep -m1 versionName; }
tap() { # presses the button with this text
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml
  at=$(python3 -c "
import re,sys
for n in re.findall(r'<node [^>]*>',open('u.xml').read()):
    if re.search(r'text=\"(%s)\"'%sys.argv[1],n,re.I): x=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n)[1]))); print((x[0]+x[2])//2,(x[1]+x[3])//2); break" "$1"); echo "TAP $1 at [$at]"; [ -n "$at" ] && adb shell input tap $at; }
quiet() { grep -E "Betts|look|update|Update" | grep -vE "GC freed|PackageCache" | tail -5; }
adb install -g old.apk; echo "STEP installed $(version)"
open_app 12; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot 1-before
adb shell dumpsys activity activities | grep -m1 ResumedActivity | grep -q MainActivity || { echo "STEP sign-in failed, stopping"; exit 1; }
python3 .github/screens/github.py holiday; open_app; shot 2-new-holiday-home
key $UP $LEFT $OK; sleep 8; shot 3-new-holiday-signin; key $OK; sleep 10
python3 .github/screens/github.py broken; open_app; shot 4-broken-look-ignored
adb logcat -d | grep -m2 -iE "mistake in it|Now using look" | sed 's/^/STEP /'
python3 .github/screens/github.py release new.apk "$1"; open_app; shot 5-update-offer
key $OK; sleep 4; shot 6-needs-setting
key $OK; sleep 5; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/STEP setting /'; adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 62 s.jpg; echo "SHOT 7 7-setting"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
adb shell appops set $A REQUEST_INSTALL_PACKAGES allow; key $BACK; sleep 12
adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/STEP installer /'; adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 62 s.jpg; echo "SHOT 8 8-android-asks"; base64 -w 3000 s.jpg | sed 's/^/IMG /'
# With the remote, since a tap would put the TV in touch mode, where nothing is ever selected
key $LEFT $OK; sleep 25; echo "STEP after update $(version)"
open_app; shot 9-after-update
for i in 1 2 3; do adb shell cmd package compile --reset $A >/dev/null; open_app 16; shot "slow-start-$i"; done
adb logcat -d | grep -E "AndroidRuntime|FATAL|ACRA caught" | head -5
