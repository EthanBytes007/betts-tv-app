#!/bin/bash
# Joins the beta, goes back, and then gets the next version for everyone. Started by beta-test.yaml.
. .github/screens/lib.sh
A=tv.betts.app; open_app() { adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep "${1:-22}"; }
version() { adb shell dumpsys package $A | grep -m2 -E "versionCode|versionName" | tr -s ' \r\n' ' '; }
settings() { key $UP; sleep 1; key $RIGHT $RIGHT $OK; sleep 3; for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 3; } # About is the last one
update() { key $OK; sleep 14; adb shell dumpsys window | grep -m1 mCurrentFocus | sed 's/^/STEP asks /'; key $LEFT $OK; sleep 25; echo "STEP $1: $(version)"; }
adb install -g old.apk; adb shell appops set $A REQUEST_INSTALL_PACKAGES allow; echo "STEP installed: $(version)"
open_app 12; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot home
settings 6; shot about; key $DOWN $DOWN; key $OK; sleep 6; shot on-without-a-beta
key $OK; sleep 5; shot off-again
python3 .github/screens/github.py versions beta beta.apk 1.2.0-beta.1 2000012 back.apk 1.1.2 2000013
open_app; shot not-offered-when-off
settings 6; key $DOWN $DOWN; key $OK; sleep 6; shot on-with-a-beta; key $BACK; sleep 2; key $BACK; sleep 4; shot beta-offer
update "after joining"; open_app; shot on-the-beta
settings 6; shot about-on-the-beta; key $DOWN $DOWN; key $OK; sleep 6; shot off; key $BACK; sleep 2; key $BACK; sleep 4; shot way-back-offer
update "after going back"; open_app; shot back-to-normal
python3 .github/screens/github.py versions normal next.apk 1.2.0 2000014
open_app; shot next-version-offer; update "after the next version"; open_app; shot next-version
key $UP $LEFT $OK; sleep 9; key $RIGHT $OK; sleep 4; adb shell input text "guest1234"; sleep 1; key $ENTER; sleep 16; settings 5; shot guest-about
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
