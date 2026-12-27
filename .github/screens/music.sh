#!/bin/bash
# Listens for the theme song on a show's pages, by asking Android what is playing.
. .github/screens/lib.sh
A=tv.betts.app; adb install -g out/betts-tv.apk
start() { for try in 1 2 3 4; do adb shell am force-stop $A; adb shell am start -n $A/org.jellyfin.androidtv.ui.startup.StartupActivity >/dev/null; sleep 18; adb shell dumpsys window | grep mCurrentFocus | grep -q $A && break; done; }
hears() { sleep "${2:-1}"; uid=$(adb shell dumpsys package $A | grep -m1 -oE "(userId|appId)=[0-9]+" | cut -d= -f2)
  echo "STEP $1: playing $(adb shell dumpsys audio | grep "AudioPlaybackConfiguration" | grep "u/pid:$uid" | grep -c "state:started"), log: $(adb logcat -d | grep -oE "Theme song (started|stopped)" | cut -d' ' -f3 | tr '\n' ' ')"; }
start; key $OK; sleep 4; adb shell input text "10.0.2.2:8096"; sleep 2; key $ENTER; sleep 12
key $RIGHT $OK; sleep 5; adb shell input text "test1234"; sleep 2; key $ENTER; sleep 18; shot home; hears home
key $DOWN $RIGHT $OK; sleep 6; shot library; key $OK; hears "show page" 7; shot show
key $DOWN; sleep 1; key $OK; hears "one page further" 6; shot further
key $BACK; hears "back on the show page" 4; shot show-again
key $OK; sleep 5; key $OK; hears "watching an episode (its own sound is 1)" 9; shot watching; key $BACK; key $BACK; hears "after watching" 6; shot after-watching
key $BACK; hears "back on the show after watching" 4; key $BACK; hears "library" 4; shot library-again; key $OK; hears "opened again" 7; shot opened-again; key 3; hears "TV home button" 4
start; key $UP; key $RIGHT $RIGHT $OK; sleep 3; key $DOWN $DOWN $DOWN $DOWN $OK; sleep 3; key $DOWN $DOWN $DOWN $DOWN $DOWN; sleep 1; shot setting; key $OK; sleep 1; shot setting-off; key $BACK; sleep 1; key $BACK; sleep 2
key $DOWN; key $DOWN; key $RIGHT $OK; sleep 6; key $OK; hears "turned off" 7; shot show-turned-off
echo "STEP crashes: $(adb logcat -d | grep -c 'ACRA caught')"
