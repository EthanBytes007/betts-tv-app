#!/bin/bash
# Every settings page, with something selected on each.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
S=$A/org.jellyfin.androidtv.ui.startup.StartupActivity
for try in 1 2 3 4; do adb shell am force-stop $A; sleep 4; adb shell am start -n $S >/dev/null; sleep 20; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18
key $UP; sleep 1; key $RIGHT $RIGHT $RIGHT $OK; sleep 3; shot main
page() { for i in $(seq "$1"); do key $DOWN; done; key $OK; sleep 2; shot "$2"; }
back() { key $BACK; sleep 2; }
page 0 sign-in; key $OK; sleep 2; shot auto-sign-in; back; back
page 1 appearance; key $DOWN; key $OK; sleep 1; shot appearance-switch-off; key $OK; for i in 1 2 3 4 5 6 7 8; do key $DOWN; done; shot appearance-end; key $OK; sleep 2; shot appearance-last-page; back; back
page 1 themes; back
page 1 screensaver; back
page 1 playback; for i in 1 2 3 4 5; do key $DOWN; done; shot playback-more; key $DOWN $DOWN $DOWN $DOWN; key $OK; sleep 2; shot playback-page; for i in 1 2 3 4 5 6; do key $DOWN; done; shot playback-page-more; back; back
page 1 reports; back
page 1 about; back; shot main-end
back; shot closed
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
