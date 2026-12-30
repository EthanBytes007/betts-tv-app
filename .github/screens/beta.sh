#!/bin/bash
# Joins the beta, goes back, and then gets the next version for everyone. Started by beta-test.yaml.
. .github/screens/lib.sh
A=tv.betts.app; open_app() { adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep "${1:-22}"; }
version() { adb shell dumpsys package $A | grep -m2 -E "versionCode|versionName" | tr -s ' \r\n' ' '; }
settings() { key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 3; } # About is the last one
opened() { adb shell dumpsys window | grep mCurrentFocus | grep -q "$A" && echo yes || echo no; }
update() { key $OK; sleep 14; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/STEP asks /'; key $LEFT $OK; sleep 25; sleep 8; echo "STEP $1: $(version) | opened by itself: $(opened)"; [ "$(opened)" = yes ] && shot "$(echo "$1" | tr " " -)"; true; }
adb install -g old.apk; adb shell appops set $A REQUEST_INSTALL_PACKAGES allow; echo "STEP installed: $(version)"
open_app 12; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot home
settings 6; shot about; key $DOWN $DOWN; key $OK; sleep 6; shot on-without-a-beta
key $OK; sleep 5; shot off-again
python3 .github/screens/github.py versions beta beta.apk 1.7.0-beta.1 2000012 back.apk 1.6.0 2000013
open_app; shot not-offered-when-off
settings 6; key $DOWN $DOWN; key $OK; sleep 6; shot beta-offer; key $OK; sleep 3; shot asks-to-reopen; key $OK; sleep 5; adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/STEP setting /"; adb exec-out screencap -p > s.png; convert s.png -resize 960x -quality 62 s.jpg; n=$((n+1)); echo "SHOT $n the-setting"; base64 -w 3000 s.jpg | sed "s/^/IMG /"
adb shell appops set $A SYSTEM_ALERT_WINDOW allow; key $BACK; sleep 14; adb shell dumpsys window | grep -m1 mCurrentFocus | sed "s/^/STEP asks /"; key $LEFT $OK; sleep 33; echo "STEP after joining: $(version) | opened by itself: $(opened)"; adb logcat -d | grep -E "Background activity|Opening again" | cut -c1-200 | tail -4 | sed "s/^/STEP log /"; open_app; shot on-the-beta
settings 6; shot about-on-the-beta; key $DOWN $DOWN; key $OK; sleep 6; shot way-back-offer
update "after going back"; open_app; shot back-to-normal
python3 .github/screens/github.py versions normal next.apk 1.7.0 2000014
open_app; shot next-version-offer; adb shell appops set $A SYSTEM_ALERT_WINDOW deny; update "after the next version"; open_app; shot next-version; settings 6; shot about-next-version; key $BACK; sleep 1; key $BACK; sleep 2; key $UP $DOWN
key $UP $LEFT $OK; sleep 9; key $RIGHT $OK; sleep 4; adb shell input text "guest1234"; sleep 1; key $ENTER; sleep 16; settings 5; shot guest-about
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
