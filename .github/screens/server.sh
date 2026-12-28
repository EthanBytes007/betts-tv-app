#!/bin/bash
# First start of an app that knows its server, and of one whose server can't be reached.
. .github/screens/lib.sh
A=tv.betts.app; open_app() { adb shell am force-stop $A; adb logcat -c; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep "$1"; }
adb install -g right.apk; sleep 10
open_app 9; shot right-9s; sleep 12; shot right; echo "STEP $(adb logcat -d | grep -oE "Startup animation: .*|Unable to connect to the server.*" | tr '\n' ' ')"
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot signed-in
open_app 20; shot second-start
adb uninstall $A; adb install -g wrong.apk; open_app 9; shot wrong-9s; sleep 20; shot wrong; echo "STEP $(adb logcat -d | grep -oE "Startup animation: .*|Unable to connect to the server.*" | cut -c1-200 | tr '\n' ' ')"
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
