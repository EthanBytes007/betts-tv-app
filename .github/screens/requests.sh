#!/bin/bash
# Lists what the app asks the server for, to find anything it asks twice.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk; adb logcat -G 16M
asks() { echo "STEP == $1"; adb logcat -d -v time | grep -oE "[0-9:.]+ I/[^ ]+ *\( *[0-9]+\): (GET|POST) http://10.0.2.2:8096[^ ]*" | sed -E 's/I\/[^:]*: //; s#http://10.0.2.2:8096##' | cut -c1-700 | sed 's/^/STEP /'; adb logcat -c; }
adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 18
key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; adb logcat -c; key $ENTER; sleep 25; asks "home after signing in"
key $DOWN $DOWN; sleep 4; asks "down on home"; key $OK; sleep 9; asks "opened"; key $BACK; sleep 6; asks "back on home"
key $UP $UP $UP $UP; key $RIGHT $RIGHT $OK; sleep 8; asks "search page"; key $DOWN $RIGHT $OK; sleep 9; asks "a title from search"
key $OK; sleep 14; asks "playing"; key $BACK $BACK; sleep 8; asks "back on the title"; key $BACK; sleep 5; asks "back on search"
adb shell am force-stop $A; adb logcat -c; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 16; key $OK; sleep 16; asks "started again"
