#!/bin/bash
# Turns on beta updates for the beta looks from GitHub, then shows the everyday look's logos.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk
# Google's own home screen likes to open windows over the app right after the TV starts
for try in 1 2 3 4; do
  adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 20
  adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break
done
shot start
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot signed-in
settings() { key $UP; sleep 1; key $RIGHT $RIGHT $OK; sleep 3; for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 3; }
settings 6; key $DOWN $DOWN; key $OK; sleep 12; shot beta-on; key $BACK; sleep 2; key $BACK; sleep 2; key $BACK; sleep 3; shot closed
settings 2; key $DOWN $OK; sleep 3; shot theatre-picked; key $BACK; sleep 2; key $BACK; sleep 3; shot home
key $DOWN $DOWN; sleep 3; key $OK; sleep 6; shot library; key $BACK; sleep 5
adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 18; shot after-restart
key $UP $LEFT $OK; sleep 9; shot signin
key $RIGHT $OK; sleep 4; adb shell input text "test1234"; sleep 1; key $ENTER; sleep 18; settings 2; key $DOWN $OK; sleep 4; key $BACK; sleep 2; key $BACK; sleep 3; shot newyear-home
key $UP $LEFT $OK; sleep 9; shot newyear-signin
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
